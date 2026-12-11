package com.mit3l.tuttiplan.ui.commun

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.affichage.Plage
import com.mit3l.tuttiplan.core.affichage.Vue
import com.mit3l.tuttiplan.core.edition.FinRepetition
import com.mit3l.tuttiplan.core.edition.Frequence
import com.mit3l.tuttiplan.core.edition.Repetition
import com.mit3l.tuttiplan.core.modele.Categorie
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Dates et heures écrites dans la langue du téléphone (« lundi 8 mars », « Monday, March 8 »)
 * et selon son réglage 12 h / 24 h.
 */
class Libelles(private val contexte: Context) {

    private companion object {
        const val GRAND_TEXTE = 1.3f
        const val MINUTES_PAR_JOUR = 24 * 60L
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

    /** Date dans le formulaire : « mer. 10 mars 2027 ». */
    fun dateCourte(date: LocalDate): String = date.format(format("EEEdMMMyyyy"))

    /** Nom de jour complet (TalkBack) : « mardi ». */
    fun nomJour(jour: DayOfWeek): String = jour.getDisplayName(TextStyle.FULL, locale)

    /** Initiale du jour : « M » (mardi). */
    fun nomJourEtroit(jour: DayOfWeek): String = jour.getDisplayName(TextStyle.NARROW, locale)

    /** Nom de jour abrégé : « mar. ». */
    fun nomJourCourt(jour: DayOfWeek): String = jour.getDisplayName(TextStyle.SHORT, locale)

    /** Fuseau horaire lisible : « Paris (UTC+01:00) », avec le décalage à l'[instant] donné. */
    fun fuseau(zone: ZoneId, instant: Instant): String {
        val ville = zone.id.substringAfterLast('/').replace('_', ' ')
        val decalage = zone.rules.getOffset(instant)
        val utc = if (decalage == ZoneOffset.UTC) "UTC" else "UTC${decalage.id}"
        return "$ville ($utc)"
    }

    fun categorie(c: Categorie?): String = contexte.getString(
        when (c) {
            null -> R.string.categorie_aucune
            Categorie.PERSO -> R.string.categorie_perso
            Categorie.TRAVAIL -> R.string.categorie_travail
            Categorie.FAMILLE -> R.string.categorie_famille
            Categorie.SPORT -> R.string.categorie_sport
            Categorie.MUSIQUE -> R.string.categorie_musique
            Categorie.SANTE -> R.string.categorie_sante
            Categorie.AUTRE -> R.string.categorie_autre
        },
    )

    private fun pluriel(id: Int, n: Int, vararg args: Any): String = contexte.resources.getQuantityString(id, n, *args)

    /** « Toutes les 2 semaines, le mar., jeu., jusqu'au 30 juin 2027 ». */
    fun repetition(r: Repetition): String = when (r) {
        Repetition.Aucune -> contexte.getString(R.string.repetition_aucune)
        is Repetition.Personnalisee -> contexte.getString(R.string.repetition_personnalisee)
        is Repetition.Reguliere -> {
            val n = r.intervalle
            var texte = when (r.frequence) {
                Frequence.QUOTIDIENNE -> if (n == 1) contexte.getString(R.string.repetition_chaque_jour) else pluriel(R.plurals.repetition_tous_les_n_jours, n, n)
                Frequence.HEBDOMADAIRE -> if (n == 1) contexte.getString(R.string.repetition_chaque_semaine) else pluriel(R.plurals.repetition_toutes_les_n_semaines, n, n)
                Frequence.MENSUELLE -> if (n == 1) contexte.getString(R.string.repetition_chaque_mois) else pluriel(R.plurals.repetition_tous_les_n_mois, n, n)
                Frequence.ANNUELLE -> if (n == 1) contexte.getString(R.string.repetition_chaque_annee) else pluriel(R.plurals.repetition_tous_les_n_ans, n, n)
            }
            if (r.frequence == Frequence.HEBDOMADAIRE && r.jours.isNotEmpty()) {
                texte = contexte.getString(R.string.repetition_avec_jours, texte, r.jours.sorted().joinToString(", ") { nomJourCourt(it) })
            }
            when (val fin = r.fin) {
                FinRepetition.Jamais -> texte
                is FinRepetition.Le -> contexte.getString(R.string.repetition_jusqu_au, texte, dateCourte(fin.date))
                is FinRepetition.Apres -> pluriel(R.plurals.repetition_n_fois, fin.fois, texte, fin.fois)
            }
        }
    }

    /**
     * « 30 minutes avant », « 1 jour avant » ; pour une journée entière, l'heure du rappel :
     * « La veille à 09:00 ».
     */
    fun rappel(r: Rappel, journeeEntiere: Boolean): String {
        val minutes = r.avant.toMinutes()
        if (journeeEntiere) {
            // Rappel compté depuis minuit le jour de l'événement.
            val jours = ((minutes + MINUTES_PAR_JOUR - 1) / MINUTES_PAR_JOUR).toInt()
            val heureRappel = heure(LocalTime.MIDNIGHT.plusMinutes(jours * MINUTES_PAR_JOUR - minutes))
            return when (jours) {
                0 -> contexte.getString(R.string.rappel_jour_meme, heureRappel)
                1 -> contexte.getString(R.string.rappel_veille, heureRappel)
                else -> pluriel(R.plurals.rappel_jours_avant_a, jours, jours, heureRappel)
            }
        }
        return when {
            minutes == 0L -> contexte.getString(R.string.rappel_au_debut)
            minutes % (7 * MINUTES_PAR_JOUR) == 0L -> (minutes / (7 * MINUTES_PAR_JOUR)).toInt().let { pluriel(R.plurals.rappel_semaines_avant, it, it) }
            minutes % MINUTES_PAR_JOUR == 0L -> (minutes / MINUTES_PAR_JOUR).toInt().let { pluriel(R.plurals.rappel_jours_avant, it, it) }
            minutes % 60 == 0L -> (minutes / 60).toInt().let { pluriel(R.plurals.rappel_heures_avant, it, it) }
            else -> minutes.toInt().let { pluriel(R.plurals.rappel_minutes_avant, it, it) }
        }
    }

    /** Date de début d'une occurrence dans le fuseau de l'appareil. */
    fun dateLocale(m: Moment, fuseau: ZoneId): LocalDate = when (m) {
        is Moment.Jour -> m.date
        is Moment.Horaire -> m.versInstant(fuseau).atZone(fuseau).toLocalDate()
    }
}
