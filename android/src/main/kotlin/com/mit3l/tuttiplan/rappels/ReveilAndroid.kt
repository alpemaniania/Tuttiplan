package com.mit3l.tuttiplan.rappels

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.time.Instant

/**
 * Alarme du prochain rappel, via l'AlarmManager d'Android.
 *
 * Alarme exacte, même téléphone en veille (permission USE_EXACT_ALARM, accordée aux agendas).
 * Si Android la refuse quand même (Android 12 avec l'autorisation retirée), alarme approchée :
 * le rappel peut alors arriver avec quelques minutes de retard, mais il arrive.
 */
class ReveilAndroid(private val contexte: Context) : Reveil {

    private val alarmes = contexte.getSystemService(AlarmManager::class.java)

    override fun programmer(quand: Instant) {
        // Même requête à chaque fois : la nouvelle alarme remplace la précédente.
        val intention = PendingIntent.getBroadcast(
            contexte,
            0,
            Intent(contexte, RecepteurReveil::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val t = quand.toEpochMilli()
        val exacte = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms()
        try {
            if (exacte) {
                alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, intention)
            } else {
                alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, intention)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Alarme exacte refusée, alarme approchée", e)
            alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, intention)
        }
    }

    private companion object {
        const val TAG = "ReveilAndroid"
    }
}
