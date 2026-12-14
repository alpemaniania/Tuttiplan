package com.mit3l.tuttiplan.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.donnees.BaseTuttiplan
import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.donnees.DepotReglages
import com.mit3l.tuttiplan.ui.agenda.TAG_GRILLE_HORAIRE
import com.mit3l.tuttiplan.ui.agenda.TAG_LISTE
import com.mit3l.tuttiplan.ui.agenda.TAG_MAINTENANT
import com.mit3l.tuttiplan.ui.agenda.TAG_TITRE
import com.mit3l.tuttiplan.ui.agenda.tagColonne
import com.mit3l.tuttiplan.ui.evenement.TAG_CHAMP_TITRE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** L'app entière, lancée sur l'ordinateur (Robolectric), le mercredi 10 mars 2027 à 10 h. */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class)
abstract class AppTestBase {

    private lateinit var base: BaseTuttiplan
    private val porteeReglages = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * Ferme la base après l'arrêt de l'écran (règle extérieure). Fermée plus tôt, dans un
     * @After, une lecture encore en cours (changement de semaine…) échouait : « Database is closed ».
     */
    @get:Rule(order = 0)
    val fermerBase: TestRule = object : ExternalResource() {
        override fun after() {
            if (::base.isInitialized) base.close()
            porteeReglages.cancel()
        }
    }

    /** Règle avec accès à l'activité (demande d'autorisation des notifications). */
    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Notifications autorisées sur le téléphone simulé (modifiable par un test avant l'action). */
    protected var notificationsAutorisees = true

    /** Événement à ouvrir, comme quand on touche une notification de rappel. */
    protected val aOuvrir = MutableStateFlow<EcranEvenement?>(null)

    protected val paris: ZoneId = ZoneId.of("Europe/Paris")
    protected lateinit var depot: DepotAgenda
    protected lateinit var reglages: DepotReglages
    protected lateinit var perso: Calendrier
    protected lateinit var conteneur: Conteneur

    @Before
    fun demarrer() {
        base = BaseTuttiplan.enMemoire(ApplicationProvider.getApplicationContext())
        depot = DepotAgenda(base)
        // Un fichier de réglages neuf par test.
        reglages = DepotReglages.ouvrir(ApplicationProvider.getApplicationContext(), "reglages-${UUID.randomUUID()}", porteeReglages)
        runBlocking {
            perso = depot.assurerCalendrierParDefaut("Personnel", paris)!!
            depot.enregistrer(
                listOf(
                    evt("Dentiste", "2027-03-10T09:00", "2027-03-10T09:30"),
                    evt("Appel", "2027-03-10T09:15", "2027-03-10T09:45"),
                    evt("Répétition", "2027-03-02T19:00", "2027-03-02T21:00", rrule = "FREQ=WEEKLY;BYDAY=TU"),
                    evt("Concert", "2027-03-20T20:30", "2027-03-20T23:00"),
                    Evenement(
                        id = UUID.randomUUID(), calendrierId = perso.id, uid = "anniversaire@test", titre = "Anniversaire",
                        debut = Moment.jour("2027-03-12"), fin = Moment.jour("2027-03-13"),
                    ),
                    Evenement(
                        id = UUID.randomUUID(), calendrierId = perso.id, uid = "vacances@test", titre = "Vacances",
                        debut = Moment.jour("2027-04-19"), fin = Moment.jour("2027-04-22"),
                    ),
                ),
            )
        }
        conteneur = Conteneur(
            depot = depot,
            reglages = reglages,
            horloge = Clock.fixed(Instant.parse("2027-03-10T09:00:00Z"), paris),
            fuseau = { paris },
            debutSemaine = { DayOfWeek.MONDAY },
            notificationsAutorisees = { notificationsAutorisees },
        )
        compose.setContent { AppTuttiplan(conteneur, aOuvrir) }
    }

    private fun evt(titre: String, debut: String, fin: String, rrule: String? = null) = Evenement(
        id = UUID.randomUUID(), calendrierId = perso.id, uid = "$titre@test", titre = titre,
        debut = Moment.horaire(debut, "Europe/Paris"), fin = Moment.horaire(fin, "Europe/Paris"),
        lieu = "Auxerre", recurrence = rrule?.let(::Recurrence),
    )

    /** Texte affiché, ou description lue par TalkBack (grilles : cases et blocs). */
    private fun texteOuDescription(texte: String) = hasText(texte, substring = true) or hasContentDescription(texte, substring = true)

    /** Les lectures de la base se font en arrière-plan : on attend que le texte apparaisse. */
    protected fun attendre(texte: String) = compose.waitUntilAtLeastOneExists(texteOuDescription(texte), 5_000)

    protected fun existe(texte: String) = compose.onAllNodes(texteOuDescription(texte)).fetchSemanticsNodes().isNotEmpty()

    /** Bloc d'un événement dans la grille horaire : sa description commence par son titre. */
    protected fun bloc(titre: String) = SemanticsMatcher("événement « $titre »") { noeud ->
        noeud.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith("$titre, ") }
    }

    protected fun titre(): String =
        compose.onNodeWithTag(TAG_TITRE).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()
}

@Config(qualifiers = "en")
class AppTuttiplanTest : AppTestBase() {

    @Test
    fun `s'ouvre sur la semaine en cours, descendue vers l'heure actuelle`() {
        attendre("Dentiste")
        assertTrue("titre : ${titre()}", titre().contains("8") && titre().contains("14"))
        // Il est 10 h : la grille commence vers 9 h, le dentiste (9 h) est visible sans défiler.
        compose.onNode(bloc("Dentiste")).assertIsDisplayed()
        compose.onNode(bloc("Répétition")).assertExists() // mardi 19 h, plus bas
        compose.onNode(bloc("Anniversaire")).assertIsDisplayed() // journée entière : bandeau du haut
        compose.onNodeWithTag(TAG_MAINTENANT).assertExists()
        assertFalse(existe("Concert"))
    }

    @Test
    fun `evenements qui se chevauchent - cote a cote`() {
        attendre("Appel")
        val dentiste = compose.onNode(bloc("Dentiste")).fetchSemanticsNode().boundsInRoot
        val appel = compose.onNode(bloc("Appel")).fetchSemanticsNode().boundsInRoot
        assertTrue("$dentiste / $appel", appel.left >= dentiste.right)
        // L'appel (9 h 15) commence pendant le dentiste (9 h - 9 h 30).
        assertTrue("$dentiste / $appel", appel.top > dentiste.top && appel.top < dentiste.bottom)
    }

    @Test
    fun `periode suivante puis retour a aujourd'hui`() {
        attendre("Dentiste")
        compose.onNodeWithContentDescription("Next period").performClick()
        attendre("Concert") // samedi 20 mars
        assertFalse(existe("Dentiste"))
        // Aujourd'hui n'est pas dans cette semaine : pas de ligne « maintenant ».
        assertTrue(compose.onAllNodesWithTag(TAG_MAINTENANT).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Today").performClick()
        attendre("Dentiste")
    }

    @Test
    fun `glisser vers la gauche - semaine suivante`() {
        attendre("Dentiste")
        compose.onNodeWithTag(TAG_GRILLE_HORAIRE).performTouchInput { swipeLeft() }
        attendre("Concert")
        assertTrue("titre : ${titre()}", titre().contains("15") && titre().contains("21"))
    }

    @Test
    fun `toucher un jour de la semaine - vue jour`() {
        attendre("Dentiste")
        compose.onNode(hasContentDescription("Today, Wednesday, March 10", substring = true)).performClick()
        compose.waitUntil(5_000) { titre().contains("Wednesday") }
        compose.onNode(bloc("Dentiste")).assertIsDisplayed()
        assertFalse(existe("Répétition"))
    }

    @Test
    fun `toucher un creneau vide - nouvel evenement`() {
        attendre("Dentiste")
        // 10 h 30 mercredi : rien de prévu. Les coordonnées d'un toucher partent du haut de la partie
        // visible de la colonne (la grille a défilé vers 9 h) : on retire la partie cachée au-dessus.
        val colonne = compose.onNodeWithTag(tagColonne(LocalDate.parse("2027-03-10")))
        val noeud = colonne.fetchSemanticsNode()
        val cache = noeud.boundsInRoot.top - noeud.positionInRoot.y
        val y = with(compose.density) { (48.dp * 10.5f).toPx() } - cache
        colonne.performTouchInput { click(Offset(centerX, y)) }
        // Formulaire ouvert sur ce créneau : début à 10 h.
        compose.waitUntilAtLeastOneExists(hasText("Save"), 5_000)
        compose.onNodeWithTag(TAG_CHAMP_TITRE).assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasText("10:00", substring = true)).fetchSemanticsNodes().isNotEmpty())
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
        compose.onNode(bloc("Dentiste")).performClick()
        attendre("Auxerre")
        compose.onNodeWithText("Dentiste").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Today"), 5_000)
    }

    @Test
    fun `boutons nouvel evenement, agendas et reglages`() {
        compose.onNodeWithContentDescription("New event").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Save"), 5_000)
        compose.onNodeWithContentDescription("Close").performClick()

        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Settings").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Same as the phone"), 5_000)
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
        compose.onNode(hasContentDescription("Aujourd'hui, mercredi 10 mars", substring = true)).assertIsDisplayed()
    }
}
