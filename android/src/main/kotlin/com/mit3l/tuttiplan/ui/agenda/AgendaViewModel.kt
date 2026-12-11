package com.mit3l.tuttiplan.ui.agenda

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.core.affichage.Agencement
import com.mit3l.tuttiplan.core.affichage.JourPlace
import com.mit3l.tuttiplan.core.affichage.PlacementHoraire
import com.mit3l.tuttiplan.core.affichage.Plage
import com.mit3l.tuttiplan.core.affichage.Vue
import com.mit3l.tuttiplan.core.affichage.Vues
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private const val MINUTE_MS = 60_000L

/** Ce que l'écran agenda affiche. */
data class EtatAgenda(
    val plage: Plage,
    val aujourdhui: LocalDate,
    /** Fuseau de l'appareil utilisé pour le calcul (et donc pour l'affichage). */
    val fuseau: ZoneId,
    val occurrences: List<Occurrence> = emptyList(),
    /** Occurrences de chaque jour de la plage (un événement sur plusieurs jours est sur chacun). */
    val parJour: Map<LocalDate, List<Occurrence>> = emptyMap(),
    /** Vues jour et semaine : placement de chaque jour dans la grille horaire. */
    val placement: Map<LocalDate, JourPlace> = emptyMap(),
    /** Couleur `#RRGGBB` de chaque agenda. */
    val couleurs: Map<UUID, String> = emptyMap(),
    val chargement: Boolean = true,
    /** La limite de sécurité du calcul des répétitions a été atteinte. */
    val tronque: Boolean = false,
    val erreur: Boolean = false,
    /**
     * L'autorisation des notifications a été demandée et le bandeau n'a pas été fermé :
     * si les notifications sont coupées, l'écran propose de les activer.
     */
    val proposerNotifications: Boolean = false,
) {
    /** La liste peut encore s'allonger (« voir plus loin »). */
    val peutVoirPlusLoin: Boolean get() = plage.vue == Vue.LISTE && plage.jours.size < Vues.JOURS_LISTE_MAX
}

/**
 * État de l'écran agenda : vue choisie, date affichée, occurrences de la période.
 * Les occurrences se mettent à jour seules quand la base change.
 */
class AgendaViewModel(private val conteneur: Conteneur) : ViewModel() {

    private data class Selection(val vue: Vue, val date: LocalDate, val joursListe: Long = Vues.JOURS_LISTE)

    private fun aujourdhui(): LocalDate = LocalDate.now(conteneur.horloge.withZone(conteneur.fuseau()))

    /** L'app s'ouvre sur la semaine en cours. */
    private val selection = MutableStateFlow(Selection(Vue.SEMAINE, aujourdhui()))

    private fun plage(s: Selection) = Vues.plage(s.vue, s.date, conteneur.debutSemaine(), s.joursListe)

    @OptIn(ExperimentalCoroutinesApi::class)
    val etat: StateFlow<EtatAgenda> = selection
        .flatMapLatest { s ->
            val plage = plage(s)
            val fuseau = conteneur.fuseau()
            combine(
                conteneur.depot.occurrences(plage.periode(fuseau), fuseau),
                conteneur.depot.calendriers(),
                conteneur.reglages.reglages,
            ) { resultat, calendriers, reglages ->
                // Les agendas masqués dans « Agendas » ne sont pas affichés.
                val occurrences = resultat.occurrences.filterNot { it.evenement.calendrierId in reglages.agendasMasques }
                val parJour = Agencement.parJour(occurrences, plage.jours, fuseau)
                EtatAgenda(
                    plage = plage,
                    aujourdhui = aujourdhui(),
                    fuseau = fuseau,
                    occurrences = occurrences,
                    parJour = parJour,
                    placement = if (plage.vue == Vue.JOUR || plage.vue == Vue.SEMAINE) {
                        parJour.mapValues { (jour, occurrences) -> PlacementHoraire.jour(occurrences, jour, fuseau) }
                    } else {
                        emptyMap()
                    },
                    couleurs = calendriers.associate { it.id to it.couleur },
                    chargement = false,
                    tronque = resultat.tronque,
                    proposerNotifications = reglages.notificationsDemandees && !reglages.bandeauNotificationsMasque,
                )
            }
                .onStart { emit(EtatAgenda(plage, aujourdhui(), fuseau)) }
                .catch { e ->
                    Log.e("AgendaViewModel", "Lecture de l'agenda impossible", e)
                    emit(EtatAgenda(plage, aujourdhui(), fuseau, chargement = false, erreur = true))
                }
                // Répartition par jour et placement calculés hors du fil d'affichage.
                .flowOn(Dispatchers.Default)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EtatAgenda(plage(selection.value), aujourdhui(), conteneur.fuseau()))

    /** Heure actuelle, mise à jour au début de chaque minute (ligne « maintenant » de la grille). */
    val maintenant: StateFlow<Instant> = flow {
        while (true) {
            val t = conteneur.horloge.instant()
            emit(t)
            delay(MINUTE_MS - t.toEpochMilli() % MINUTE_MS)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), conteneur.horloge.instant())

    /** Relu à chaque retour sur l'écran : l'utilisateur a pu changer le réglage dans Android. */
    fun notificationsAutorisees(): Boolean = conteneur.notificationsAutorisees()

    fun masquerBandeauNotifications() {
        viewModelScope.launch {
            runCatching { conteneur.reglages.masquerBandeauNotifications() }
                .onFailure { Log.e("AgendaViewModel", "Réglage non enregistré", it) }
        }
    }

    fun choisirVue(vue: Vue) = selection.update { it.copy(vue = vue, joursListe = Vues.JOURS_LISTE) }

    fun suivant() = selection.update { it.copy(date = Vues.deplacer(it.vue, it.date, 1)) }

    fun precedent() = selection.update { it.copy(date = Vues.deplacer(it.vue, it.date, -1)) }

    fun revenirAujourdhui() = selection.update { it.copy(date = aujourdhui()) }

    /** Depuis le mois : ouvre la vue jour sur [date]. */
    fun ouvrirJour(date: LocalDate) = selection.update { Selection(Vue.JOUR, date) }

    /** Vue liste : ajoute les jours suivants. */
    fun voirPlusLoin() = selection.update {
        it.copy(joursListe = (it.joursListe + Vues.JOURS_LISTE).coerceAtMost(Vues.JOURS_LISTE_MAX))
    }
}
