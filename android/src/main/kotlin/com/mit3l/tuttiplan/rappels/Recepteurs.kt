package com.mit3l.tuttiplan.rappels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.mit3l.tuttiplan.TuttiplanApp
import kotlinx.coroutines.launch

/** Lance [PlanificateurRappels.replanifier] en arrière-plan, sans bloquer Android. */
private fun BroadcastReceiver.replanifier(contexte: Context) {
    val app = contexte.applicationContext as TuttiplanApp
    val enCours = goAsync()
    app.portee.launch {
        try {
            app.planificateur.replanifier()
        } catch (e: Exception) {
            Log.e("Rappels", "Replanification impossible", e)
        } finally {
            enCours.finish()
        }
    }
}

/** L'alarme du prochain rappel a sonné (seule l'app peut l'envoyer : non exporté). */
class RecepteurReveil : BroadcastReceiver() {
    override fun onReceive(contexte: Context, intention: Intent) = replanifier(contexte)
}

/**
 * Événements du système après lesquels l'alarme doit être reprogrammée : redémarrage du
 * téléphone (Android efface alors toutes les alarmes), mise à jour de l'app, changement
 * d'heure ou de fuseau horaire.
 */
class RecepteurSysteme : BroadcastReceiver() {
    override fun onReceive(contexte: Context, intention: Intent) {
        // Récepteur ouvert au système : on ignore toute autre demande.
        if (intention.action in ACTIONS) replanifier(contexte)
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
