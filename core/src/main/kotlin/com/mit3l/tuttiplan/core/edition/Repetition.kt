package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Frequence(internal val code: String) {
    QUOTIDIENNE("DAILY"),
    HEBDOMADAIRE("WEEKLY"),
    MENSUELLE("MONTHLY"),
    ANNUELLE("YEARLY"),
}

/** Quand une répétition s'arrête. */
sealed interface FinRepetition {
    data object Jamais : FinRepetition

    /** Dernier jour possible (inclus). */
    data class Le(val date: LocalDate) : FinRepetition

    /** Nombre total d'occurrences, la première comprise. */
    data class Apres(val fois: Int) : FinRepetition {
        init {
            require(fois in 1..MAX) { "Nombre de fois hors limites : $fois" }
        }
    }

    companion object {
        const val MAX = 999
    }
}

/** Répétition telle que le formulaire la présente. */
sealed interface Repetition {
    data object Aucune : Repetition

    /**
     * « Toutes les [intervalle] semaines, le mardi et le jeudi, jusqu'au 30 juin ».
     * [jours] ne sert qu'aux répétitions hebdomadaires ; mensuelle = même jour du mois que le
     * début, annuelle = même date.
     */
    data class Reguliere(
        val frequence: Frequence,
        val intervalle: Int = 1,
        val jours: Set<DayOfWeek> = emptySet(),
        val fin: FinRepetition = FinRepetition.Jamais,
    ) : Repetition {
        init {
            require(intervalle in 1..INTERVALLE_MAX) { "Intervalle hors limites : $intervalle" }
        }
    }

    /**
     * Règle venue d'un autre agenda que le formulaire ne sait pas détailler (« le 2e mardi
     * du mois »…) : elle est gardée telle quelle tant que l'utilisateur ne la remplace pas.
     */
    data class Personnalisee(val rrule: String) : Repetition

    companion object {
        const val INTERVALLE_MAX = 999
    }
}

/** Passage entre [Repetition] et la règle iCalendar (RRULE, RFC 5545). */
object Repetitions {

    private val CODES_JOURS = mapOf(
        DayOfWeek.MONDAY to "MO", DayOfWeek.TUESDAY to "TU", DayOfWeek.WEDNESDAY to "WE", DayOfWeek.THURSDAY to "TH",
        DayOfWeek.FRIDAY to "FR", DayOfWeek.SATURDAY to "SA", DayOfWeek.SUNDAY to "SU",
    )
    private val JOURS_PAR_CODE = CODES_JOURS.entries.associate { (jour, code) -> code to jour }
    private val FORMAT_DATE = DateTimeFormatter.ofPattern("uuuuMMdd", Locale.ROOT)
    private val FORMAT_DATE_HEURE = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", Locale.ROOT)

    /** Ce que le formulaire comprend d'une règle ; les autres règles sont [Repetition.Personnalisee]. */
    fun depuis(recurrence: Recurrence?, debut: Moment): Repetition {
        val rrule = recurrence?.rrule ?: return Repetition.Aucune
        return lire(rrule, debut) ?: Repetition.Personnalisee(rrule)
    }

    private fun lire(rrule: String, debut: Moment): Repetition.Reguliere? {
        val parties = rrule.split(';').filter { it.isNotBlank() }.map { p ->
            val i = p.indexOf('=')
            if (i < 0) return null
            p.substring(0, i).uppercase(Locale.ROOT) to p.substring(i + 1).uppercase(Locale.ROOT)
        }
        val valeurs = parties.toMap()
        if (valeurs.size != parties.size || !CLES_COMPRISES.containsAll(valeurs.keys)) return null
        if ("COUNT" in valeurs && "UNTIL" in valeurs) return null

        val frequence = Frequence.entries.firstOrNull { it.code == valeurs["FREQ"] } ?: return null
        val intervalle = valeurs["INTERVAL"]?.let { it.toIntOrNull() ?: return null } ?: 1
        if (intervalle !in 1..Repetition.INTERVALLE_MAX) return null

        val jours = when (val byday = valeurs["BYDAY"]) {
            null -> if (frequence == Frequence.HEBDOMADAIRE) setOf(dateDe(debut).dayOfWeek) else emptySet()
            else -> {
                // « 2TU » (2e mardi) ou BYDAY hors répétition hebdomadaire : pas pour ce formulaire.
                if (frequence != Frequence.HEBDOMADAIRE) return null
                byday.split(',').map { JOURS_PAR_CODE[it] ?: return null }.toSet()
            }
        }
        val fin = when {
            "COUNT" in valeurs -> FinRepetition.Apres(valeurs.getValue("COUNT").toIntOrNull()?.takeIf { it in 1..FinRepetition.MAX } ?: return null)
            "UNTIL" in valeurs -> FinRepetition.Le(lireUntil(valeurs.getValue("UNTIL"), debut) ?: return null)
            else -> FinRepetition.Jamais
        }
        return Repetition.Reguliere(frequence, intervalle, jours, fin)
    }

    /** Date (dans le fuseau de l'événement) du UNTIL : `20270630`, `20270630T215959Z` ou `20270630T235959`. */
    private fun lireUntil(valeur: String, debut: Moment): LocalDate? = runCatching {
        when {
            valeur.length == 8 -> LocalDate.parse(valeur, FORMAT_DATE)
            valeur.endsWith("Z") -> {
                val instant = LocalDateTime.parse(valeur.dropLast(1), FORMAT_DATE_HEURE).toInstant(ZoneOffset.UTC)
                instant.atZone(fuseauDe(debut)).toLocalDate()
            }
            else -> LocalDateTime.parse(valeur, FORMAT_DATE_HEURE).toLocalDate()
        }
    }.getOrNull()

    /**
     * Règle iCalendar d'une répétition, pour un événement qui commence à [debut].
     * La fin « le 30 juin » inclut toute la journée du 30 juin (dans le fuseau de l'événement).
     */
    fun versRrule(r: Repetition.Reguliere, debut: Moment): String {
        val parties = mutableListOf("FREQ=${r.frequence.code}")
        if (r.intervalle > 1) parties += "INTERVAL=${r.intervalle}"
        if (r.frequence == Frequence.HEBDOMADAIRE) {
            val jours = r.jours.ifEmpty { setOf(dateDe(debut).dayOfWeek) }
            parties += "BYDAY=" + jours.sorted().joinToString(",") { CODES_JOURS.getValue(it) }
        }
        when (val fin = r.fin) {
            FinRepetition.Jamais -> Unit
            is FinRepetition.Apres -> parties += "COUNT=${fin.fois}"
            is FinRepetition.Le -> parties += "UNTIL=" + when (debut) {
                // Norme : UNTIL du même type que le début ; en UTC pour un horaire avec fuseau.
                is Moment.Jour -> fin.date.format(FORMAT_DATE)
                is Moment.Horaire -> {
                    val dernierInstant: Instant = fin.date.atTime(LocalTime.of(23, 59, 59)).atZone(debut.fuseau).toInstant()
                    LocalDateTime.ofInstant(dernierInstant, ZoneOffset.UTC).format(FORMAT_DATE_HEURE) + "Z"
                }
            }
        }
        return parties.joinToString(";")
    }

    private val CLES_COMPRISES = setOf("FREQ", "INTERVAL", "BYDAY", "COUNT", "UNTIL")

    private fun dateDe(m: Moment): LocalDate = when (m) {
        is Moment.Jour -> m.date
        is Moment.Horaire -> m.heureLocale.toLocalDate()
    }

    private fun fuseauDe(m: Moment): ZoneId = when (m) {
        is Moment.Jour -> ZoneOffset.UTC
        is Moment.Horaire -> m.fuseau
    }
}
