package com.mit3l.tuttiplan.rappels

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mit3l.tuttiplan.MainActivity
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.rappels.RappelAProgrammer
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.LocalDate
import java.time.ZoneId

/**
 * Notifications de rappel : une par occurrence (deux rappels du même événement mettent à jour
 * la même notification). La toucher ouvre le détail de l'événement.
 */
class NotifieurAndroid(private val contexte: Context) : Notifieur {

    override fun afficher(rappels: List<RappelAProgrammer>, fuseau: ZoneId) {
        // Sans autorisation, Android ignorerait la notification : inutile de la construire.
        if (!autorisees(contexte)) return
        val gestionnaire = NotificationManagerCompat.from(contexte)
        val libelles = Libelles(contexte)
        val aujourdhui = LocalDate.now(fuseau)
        rappels.forEach { r ->
            val o = r.occurrence
            val etiquette = etiquette(o)
            val notification = NotificationCompat.Builder(contexte, CANAL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(o.evenement.titre)
                .setContentText(texte(o, libelles, fuseau, aujourdhui))
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(o.debut.versInstant(fuseau).toEpochMilli())
                .setShowWhen(false)
                .setAutoCancel(true)
                .setContentIntent(ouvrir(o, etiquette))
                .build()
            try {
                gestionnaire.notify(etiquette, ID, notification)
            } catch (_: SecurityException) {
                // Autorisation retirée entre-temps : rien à afficher.
                return
            }
        }
    }

    /** « 14:00 – 14:30 · Auxerre », précédé du jour si ce n'est pas aujourd'hui. */
    private fun texte(o: Occurrence, libelles: Libelles, fuseau: ZoneId, aujourdhui: LocalDate): String {
        val jour = libelles.dateLocale(o.debut, fuseau)
        val horaire = libelles.horaire(o.debut, o.fin, fuseau)
        val quand = if (jour == aujourdhui) horaire else "${libelles.jour(jour)}, $horaire"
        return listOfNotNull(quand, o.evenement.lieu?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }

    private fun ouvrir(o: Occurrence, etiquette: String): PendingIntent = PendingIntent.getActivity(
        contexte,
        etiquette.hashCode(),
        Intent(contexte, MainActivity::class.java)
            .setAction(ACTION_OUVRIR)
            .putExtra(EXTRA_ID, o.evenement.id.toString())
            .putExtra(EXTRA_DEBUT, CodecTexte.ecrire(o.debut))
            .putExtra(EXTRA_FIN, CodecTexte.ecrire(o.fin))
            .putExtra(EXTRA_ORIGINE, CodecTexte.ecrire(o.dateOrigine))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val CANAL = "rappels"
        private const val ID = 1

        const val ACTION_OUVRIR = "com.mit3l.tuttiplan.OUVRIR_EVENEMENT"
        const val EXTRA_ID = "id"
        const val EXTRA_DEBUT = "debut"
        const val EXTRA_FIN = "fin"
        const val EXTRA_ORIGINE = "origine"

        /** Identifie la notification d'une occurrence (même événement, même date d'origine). */
        fun etiquette(o: Occurrence): String = "${o.evenement.id}|${CodecTexte.ecrire(o.dateOrigine)}"

        /**
         * Notifications autorisées : permission accordée (Android 13+) et non coupées dans les
         * réglages d'Android.
         */
        fun autorisees(contexte: Context): Boolean {
            val permission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(contexte, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            return permission && NotificationManagerCompat.from(contexte).areNotificationsEnabled()
        }

        /** Canal « Rappels » (Android 8+), visible et réglable dans les paramètres de l'app. */
        fun creerCanal(contexte: Context) {
            val canal = NotificationChannel(CANAL, contexte.getString(R.string.canal_rappels), NotificationManager.IMPORTANCE_HIGH).apply {
                description = contexte.getString(R.string.canal_rappels_description)
            }
            contexte.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        }
    }
}
