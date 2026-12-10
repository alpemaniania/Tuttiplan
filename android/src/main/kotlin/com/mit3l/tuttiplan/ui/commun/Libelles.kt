package com.mit3l.tuttiplan.ui.commun

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.affichage.Plage
import com.mit3l.tuttiplan.core.affichage.Vue
import com.mit3l.tuttiplan.core.modele.Moment
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Dates et heures écrites dans la langue du téléphone (« lundi 8 mars », « Monday, March 8 »)
 * et selon son réglage 12 h / 24 h.
 */
class Libelles(private val contexte: Context) {

    private companion object {
        const val GRAND_TEXTE = 1.3f
    }

    private val locale: Locale get() = contexte.resources.configuration.locales[0]

    private fun format(squelette: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, squelette), locale)

    /** Titre de l'écran agenda selon la vue. */
    fun plage(p: Plage): String = when (p.vue) {
        Vue.JOUR -> p.reference.format(format("EEEEdMMMMyyyy"))
        Vue.SEMAINE -> intervalle(p.premierJour, p.dernierJour)
        Vue.MOIS -> p.reference.format(format("MMMMyyyy"))
        Vue.LISTE -> contexte.getString(R.string.liste_a_partir_de, p.reference.format(format("dMMMM")))
    }

    /** « 8 – 14 mars 2027 », « 29 mars – 4 avril 2027 »… (format d'Android, dans la langue du téléphone). */
    fun intervalle(premier: LocalDate, dernier: LocalDate): String {
        val debut = premier.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        // Fin exclue pour Android : minuit le lendemain du dernier jour.
        val fin = dernier.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val options = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_UTC
        return DateUtils.formatDateRange(contexte, debut, fin, options)
    }

    /** En-tête de colonne de la grille : « lun. », « Mon ». */
    fun jourSemaineCourt(date: LocalDate): String = date.format(format("EEE"))

    /** En-tête de colonne quand le texte est très agrandi : « L », « M »… */
    fun jourSemaineEtroit(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEEE", locale))

    /** En-tête de colonne adapté à la taille du texte (au-delà de 130 %, la forme courte ne tient plus). */
    fun jourSemaineColonne(date: LocalDate, tailleTexte: Float): String =
        if (tailleTexte > GRAND_TEXTE) jourSemaineEtroit(date) else jourSemaineCourt(date)

    /** Numéro du jour dans la grille : « 10 ». */
    fun numeroJour(date: LocalDate): String = date.format(format("d"))

    /** Repère de la grille horaire : « 14 h » en français, « 2 PM » en anglais (selon le réglage 12/24 h). */
    fun heureRonde(heure: Int): String =
        LocalTime.of(heure, 0).format(format(if (DateFormat.is24HourFormat(contexte)) "H" else "ha"))

    /** En-tête d'un jour : « mercredi 10 mars ». */
    fun jour(date: LocalDate): String = date.format(format("EEEEdMMMM"))

    fun heure(heure: LocalTime): String =
        heure.format(format(if (DateFormat.is24HourFormat(contexte)) "Hm" else "hm"))

    /** Horaire d'une occurrence dans le fuseau de l'appareil : « 19:00 – 21:00 » ou « Toute la journée ». */
    fun horaire(debut: Moment, fin: Moment, fuseau: ZoneId): String = when (debut) {
        is Moment.Jour -> contexte.getString(R.string.toute_la_journee)
        is Moment.Horaire -> {
            val d = debut.versInstant(fuseau).atZone(fuseau)
            val f = fin.versInstant(fuseau).atZone(fuseau)
            val heureFin = heure(f.toLocalTime())
            // Fin un autre jour : on précise la date.
            val texteFin = if (f.toLocalDate() == d.toLocalDate()) heureFin else "${jour(f.toLocalDate())} $heureFin"
            "${heure(d.toLocalTime())} – $texteFin"
        }
    }

    /** Date de début d'une occurrence dans le fuseau de l'appareil. */
    fun dateLocale(m: Moment, fuseau: ZoneId): LocalDate = when (m) {
        is Moment.Jour -> m.date
        is Moment.Horaire -> m.versInstant(fuseau).atZone(fuseau).toLocalDate()
    }
}
