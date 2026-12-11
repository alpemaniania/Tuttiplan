package com.mit3l.tuttiplan

import android.app.Application
import android.util.Log
import com.mit3l.tuttiplan.donnees.BaseTuttiplan
import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.donnees.DepotReglages
import com.mit3l.tuttiplan.rappels.NotifieurAndroid
import com.mit3l.tuttiplan.rappels.PlanificateurRappels
import com.mit3l.tuttiplan.rappels.ReveilAndroid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds

/** Point de départ de l'app : crée le [Conteneur] une seule fois pour tous les écrans. */
class TuttiplanApp : Application() {

    val conteneur: Conteneur by lazy {
        Conteneur(
            depot = DepotAgenda(BaseTuttiplan.ouvrir(this)),
            reglages = DepotReglages.ouvrir(this),
            notificationsAutorisees = { NotifieurAndroid.autorisees(this) },
        )
    }

    /** Rappels : alarme du prochain rappel et notifications. */
    val planificateur: PlanificateurRappels by lazy {
        PlanificateurRappels(conteneur.depot, conteneur.reglages, conteneur.horloge, conteneur.fuseau, ReveilAndroid(this), NotifieurAndroid(this))
    }

    /** Tâches de fond liées à la vie de l'app (pas à un écran). */
    val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        NotifieurAndroid.creerCanal(this)
        // Premier lancement : un agenda « Personnel » pour pouvoir créer des événements tout de suite.
        portee.launch {
            runCatching { conteneur.depot.assurerCalendrierParDefaut(getString(R.string.calendrier_par_defaut), ZoneId.systemDefault()) }
                .onFailure { Log.e("TuttiplanApp", "Création de l'agenda par défaut impossible", it) }
        }
        // Rappels recalculés au lancement, puis à chaque événement créé, modifié ou supprimé.
        portee.launch {
            conteneur.depot.changementsEvenements()
                .debounce(DELAI_REPLANIFICATION)
                .collect {
                    runCatching { planificateur.replanifier() }
                        .onFailure { Log.e("TuttiplanApp", "Rappels non programmés", it) }
                }
        }
    }

    private companion object {
        /** Plusieurs écritures d'affilée (série modifiée) : un seul recalcul. */
        val DELAI_REPLANIFICATION = 500.milliseconds
    }
}
