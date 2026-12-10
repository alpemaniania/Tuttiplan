package com.mit3l.tuttiplan.core.ics

import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import net.fortuna.ical4j.model.TimeZoneRegistryImpl
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Écriture d'un fichier ICS (RFC 5545).
 *
 * Le texte est produit directement (format simple et stable) ; ical4j ne sert qu'à fournir
 * les définitions de fuseaux horaires (VTIMEZONE) intégrées à la bibliothèque.
 */
internal object EcritureIcs {

    private const val FIN_LIGNE = "\r\n"
    private const val LONGUEUR_MAX_OCTETS = 75
    private val FORMAT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val FORMAT_DATE_HEURE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val registreFuseaux by lazy { TimeZoneRegistryImpl() }

    fun ecrire(evenements: List<Evenement>, nomCalendrier: String?, horodatage: Instant): String {
        val lignes = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Tuttiplan//Tuttiplan//FR",
            "CALSCALE:GREGORIAN",
        )
        nomCalendrier?.let { lignes += "X-WR-CALNAME:${echapper(it)}" }

        // Un VTIMEZONE par fuseau utilisé (exigé par la norme pour chaque TZID).
        evenements.flatMap(::fuseauxUtilises).distinct().sortedBy { it.id }.forEach { lignes += vTimezone(it) }

        evenements.forEach { lignes += vEvent(it, horodatage) }
        lignes += "END:VCALENDAR"
        return lignes.joinToString(FIN_LIGNE, postfix = FIN_LIGNE) { plier(it) }
    }

    private fun vEvent(e: Evenement, horodatage: Instant): List<String> = buildList {
        add("BEGIN:VEVENT")
        add("UID:${echapper(e.uid)}")
        add("DTSTAMP:${utc(if (e.modifieLe == Instant.EPOCH) horodatage else e.modifieLe)}")
        add(propriete("DTSTART", e.debut))
        add(propriete("DTEND", e.fin))
        add("SUMMARY:${echapper(e.titre)}")
        e.description?.let { add("DESCRIPTION:${echapper(it)}") }
        e.lieu?.let { add("LOCATION:${echapper(it)}") }
        add("STATUS:${statut(e.statut)}")
        add("SEQUENCE:${(e.version - 1).coerceAtLeast(0)}")
        if (e.modifieLe != Instant.EPOCH) add("LAST-MODIFIED:${utc(e.modifieLe)}")
        e.categorie?.let { add("CATEGORIES:${CategoriesIcs.versIcs(it)}") }
        e.recurrence?.let { r ->
            add("RRULE:${r.rrule}")
            addAll(listeDeDates("EXDATE", r.exdates))
            addAll(listeDeDates("RDATE", r.rdates))
        }
        e.recurrenceId?.let { add(propriete("RECURRENCE-ID", it)) }
        e.rappels.sorted().forEach { r ->
            add("BEGIN:VALARM")
            add("ACTION:DISPLAY")
            add("DESCRIPTION:${echapper(e.titre)}")
            // Durée exacte (ex. -PT30M, -PT15H), relative au début de l'événement.
            add("TRIGGER:${if (r.avant.isZero) "PT0S" else "-${r.avant}"}")
            add("END:VALARM")
        }
        add("END:VEVENT")
    }

    /** Ex. `DTSTART;TZID=Europe/Paris:20270312T203000`, `DTSTART;VALUE=DATE:20270312`. */
    private fun propriete(nom: String, m: Moment): String = "$nom${parametres(m)}:${valeur(m)}"

    /** EXDATE / RDATE : une ligne par type et fuseau, dates triées. */
    private fun listeDeDates(nom: String, dates: Set<Moment>): List<String> =
        dates.groupBy(::parametres).toSortedMap().map { (params, groupe) ->
            "$nom$params:" + groupe.sorted().joinToString(",") { valeur(it) }
        }

    private fun parametres(m: Moment): String = when {
        m is Moment.Jour -> ";VALUE=DATE"
        estUtc((m as Moment.Horaire).fuseau) -> ""
        else -> ";TZID=${m.fuseau.id}"
    }

    private fun valeur(m: Moment): String = when (m) {
        is Moment.Jour -> m.date.format(FORMAT_DATE)
        is Moment.Horaire -> m.heureLocale.format(FORMAT_DATE_HEURE) + if (estUtc(m.fuseau)) "Z" else ""
    }

    private fun fuseauxUtilises(e: Evenement): List<ZoneId> =
        (listOfNotNull(e.debut, e.fin, e.recurrenceId) + e.recurrence?.exdates.orEmpty() + e.recurrence?.rdates.orEmpty())
            .filterIsInstance<Moment.Horaire>()
            .map { it.fuseau }
            .filterNot(::estUtc)

    /**
     * Définition du fuseau tirée des données intégrées à ical4j. La ligne TZURL est retirée :
     * elle inviterait les autres logiciels à télécharger la définition sur Internet.
     * Fuseau absent des données : pas de VTIMEZONE (les logiciels connaissent les noms IANA).
     */
    private fun vTimezone(fuseau: ZoneId): List<String> {
        val definition = runCatching { registreFuseaux.getTimeZone(fuseau.id)?.vTimeZone?.toString() }.getOrNull()
            ?: return emptyList()
        return definition.split("\r\n", "\n")
            .filter { it.isNotEmpty() && !it.startsWith("TZURL") }
            // Les lignes déjà pliées par ical4j sont recollées : on les replie nous-mêmes.
            .fold(mutableListOf()) { acc, ligne ->
                if (ligne.startsWith(" ") && acc.isNotEmpty()) acc[acc.lastIndex] = acc.last() + ligne.drop(1) else acc += ligne
                acc
            }
    }

    private fun estUtc(fuseau: ZoneId) = fuseau.id == "UTC" || fuseau == ZoneOffset.UTC

    private fun utc(instant: Instant): String =
        instant.atZone(ZoneOffset.UTC).toLocalDateTime().withNano(0).format(FORMAT_DATE_HEURE) + "Z"

    private fun statut(s: StatutEvenement) = when (s) {
        StatutEvenement.CONFIRME -> "CONFIRMED"
        StatutEvenement.PROVISOIRE -> "TENTATIVE"
        StatutEvenement.ANNULE -> "CANCELLED"
    }

    /** Échappement des textes (RFC 5545 §3.3.11). */
    internal fun echapper(texte: String): String = texte
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\n")

    /**
     * Pliage des lignes longues (RFC 5545 §3.1) : 75 octets maximum par ligne, suite sur la
     * ligne suivante précédée d'une espace. On ne coupe jamais au milieu d'un caractère.
     */
    internal fun plier(ligne: String): String {
        if (ligne.toByteArray(Charsets.UTF_8).size <= LONGUEUR_MAX_OCTETS) return ligne
        val resultat = StringBuilder()
        var octets = 0
        var limite = LONGUEUR_MAX_OCTETS
        var i = 0
        while (i < ligne.length) {
            val point = ligne.codePointAt(i)
            val caractere = String(Character.toChars(point))
            val taille = caractere.toByteArray(Charsets.UTF_8).size
            if (octets + taille > limite) {
                resultat.append(FIN_LIGNE).append(' ')
                octets = 0
                limite = LONGUEUR_MAX_OCTETS - 1 // l'espace de début compte
            }
            resultat.append(caractere)
            octets += taille
            i += Character.charCount(point)
        }
        return resultat.toString()
    }
}
