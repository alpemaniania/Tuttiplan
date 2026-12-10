package com.mit3l.tuttiplan.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.donnees.BaseTuttiplan
import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.ui.agenda.TAG_LISTE
import com.mit3l.tuttiplan.ui.agenda.TAG_TITRE
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** L'app entière, lancée sur l'ordinateur (Robolectric), le mercredi 10 mars 2027 à 10 h. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class)
abstract class AppTestBase {

    @get:Rule
    val compose = createComposeRule()

    protected val paris: ZoneId = ZoneId.of("Europe/Paris")
    private lateinit var base: BaseTuttiplan
    protected lateinit var depot: DepotAgenda
    protected lateinit var perso: Calendrier

    @Before
    fun demarrer() {
        base = BaseTuttiplan.enMemoire(ApplicationProvider.getApplicationContext())
        depot = DepotAgenda(base)
        runBlocking {
            perso = depot.assurerCalendrierParDefaut("Personnel", paris)!!
            depot.enregistrer(
                listOf(
                    evt("Dentiste", "2027-03-10T09:00", "2027-03-10T09:30"),
                    evt("Répétition", "2027-03-02T19:00", "2027-03-02T21:00", rrule = "FREQ=WEEKLY;BYDAY=TU"),
                    evt("Concert", "2027-03-20T20:30", "2027-03-20T23:00"),
                    Evenement(
                        id = UUID.randomUUID(), calendrierId = perso.id, uid = "vacances@test", titre = "Vacances",
                        debut = Moment.jour("2027-04-19"), fin = Moment.jour("2027-04-22"),
                    ),
                ),
            )
        }
        val conteneur = Conteneur(
            depot = depot,
            horloge = Clock.fixed(Instant.parse("2027-03-10T09:00:00Z"), paris),
            fuseau = { paris },
            debutSemaine = { DayOfWeek.MONDAY },
        )
        compose.setContent { AppTuttiplan(conteneur) }
    }

    @After
    fun arreter() = base.close()

    private fun evt(titre: String, debut: String, fin: String, rrule: String? = null) = Evenement(
        id = UUID.randomUUID(), calendrierId = perso.id, uid = "$titre@test", titre = titre,
        debut = Moment.horaire(debut, "Europe/Paris"), fin = Moment.horaire(fin, "Europe/Paris"),
        lieu = "Auxerre", recurrence = rrule?.let(::Recurrence),
    )

    /** Les lectures de la base se font en arrière-plan : on attend que le texte apparaisse. */
    protected fun attendre(texte: String) = compose.waitUntilAtLeastOneExists(hasText(texte, substring = true), 5_000)

    protected fun titre(): String =
        compose.onNodeWithTag(TAG_TITRE).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString()
}

@Config(qualifiers = "en")
class AppTuttiplanTest : AppTestBase() {

    @Test
    fun `s'ouvre sur la semaine en cours, avec ses evenements`() {
        attendre("Dentiste")
        compose.onNodeWithText("Dentiste").assertIsDisplayed()
        compose.onNodeWithText("Répétition").assertIsDisplayed() // mardi 9 mars
        assertTrue("titre : ${titre()}", titre().contains("8") && titre().contains("14"))
        assertTrue(compose.onAllNodes(hasText("Concert")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `periode suivante puis retour a aujourd'hui`() {
        attendre("Dentiste")
        compose.onNodeWithContentDescription("Next period").performClick()
        attendre("Concert") // samedi 20 mars
        assertTrue(compose.onAllNodes(hasText("Dentiste")).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Today").performClick()
        attendre("Dentiste")
    }

    private fun choisirVue(nom: String) {
        compose.onNodeWithContentDescription("Change view").performClick()
        compose.onNodeWithText(nom).performClick()
    }

    @Test
    fun `vue mois - une case par jour, annoncee avec ses evenements, qui ouvre le jour`() {
        attendre("Dentiste")
        choisirVue("Month")
        compose.waitUntil(5_000) { titre().contains("March 2027") }
        // Chaque case est un bouton décrit pour TalkBack : date + événements.
        val concert = hasContentDescription("Concert", substring = true)
        compose.waitUntilAtLeastOneExists(concert, 5_000)
        compose.onNode(hasContentDescription("Today, Wednesday, March 10", substring = true)).assertIsDisplayed()
        compose.onNode(hasContentDescription("Thursday, March 11: no events")).assertIsDisplayed()
        // 5 répétitions du mardi dans la grille (2, 9, 16, 23, 30 mars).
        assertEquals(5, compose.onAllNodes(hasContentDescription("Répétition", substring = true)).fetchSemanticsNodes().size)

        compose.onNode(concert).performClick()
        compose.waitUntil(5_000) { titre().contains("20") }
        attendre("Concert")
    }

    @Test
    fun `vue liste - jours avec evenements, puis voir plus loin`() {
        attendre("Dentiste")
        choisirVue("List")
        compose.waitUntil(5_000) { titre().startsWith("From") }
        attendre("Today, Wednesday, March 10")
        assertTrue(compose.onAllNodes(hasText("Vacances")).fetchSemanticsNodes().isEmpty())

        val plusLoin = hasText("Show the next 30 days")
        compose.onNodeWithTag(TAG_LISTE).performScrollToNode(plusLoin)
        compose.onNode(plusLoin).performClick()
        // Les jours suivants sont lus en arrière-plan : on réessaie de défiler jusqu'aux vacances
        // (du 19 au 21 avril) tant qu'elles ne sont pas chargées.
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithTag(TAG_LISTE).performScrollToNode(hasText("Vacances")) }.isSuccess
        }
        compose.onAllNodes(hasText("Vacances")).onFirst().assertIsDisplayed()
    }

    @Test
    fun `ouvrir un evenement puis revenir`() {
        attendre("Dentiste")
        compose.onNodeWithText("Dentiste").performClick()
        attendre("Auxerre")
        compose.onNodeWithText("Dentiste").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Today"), 5_000)
    }

    @Test
    fun `boutons nouvel evenement, agendas et reglages`() {
        compose.onNodeWithContentDescription("New event").performClick()
        compose.onNodeWithText("Coming soon.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Coming soon.").assertIsDisplayed()
    }
}

@Config(qualifiers = "fr")
class AppTuttiplanFrancaisTest : AppTestBase() {

    @Test
    fun `l'app est en francais sur un telephone en francais`() {
        attendre("Dentiste")
        compose.onNodeWithText("Aujourd'hui").assertIsDisplayed()
        compose.onNodeWithContentDescription("Nouvel événement").assertIsDisplayed()
        assertTrue("titre : ${titre()}", titre().contains("mars"))
        compose.onNodeWithText("Aujourd'hui, mercredi 10 mars").assertIsDisplayed()
    }
}
