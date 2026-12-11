package com.mit3l.tuttiplan

import android.app.Application
import android.util.Log
import com.mit3l.tuttiplan.donnees.BaseTuttiplan
import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.donnees.DepotReglages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Point de départ de l'app : crée le [Conteneur] une seule fois pour tous les écrans. */
class TuttiplanApp : Application() {

    val conteneur: Conteneur by lazy { Conteneur(DepotAgenda(BaseTuttiplan.ouvrir(this)), DepotReglages.ouvrir(this)) }

    /** Tâches de fond liées à la vie de l'app (pas à un écran). */
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Premier lancement : un agenda « Personnel » pour pouvoir créer des événements tout de suite.
        portee.launch {
            runCatching { conteneur.depot.assurerCalendrierParDefaut(getString(R.string.calendrier_par_defaut), ZoneId.systemDefault()) }
                .onFailure { Log.e("TuttiplanApp", "Création de l'agenda par défaut impossible", it) }
        }
    }
}
