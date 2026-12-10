package com.mit3l.tuttiplan.core.stockage

import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Écriture en texte des valeurs du modèle, pour les stocker dans une base (téléphone, serveur).
 *
 * Formats choisis lisibles et stables (ne jamais les changer sans migration) :
 * - journée entière : `2027-03-02` ;
 * - horaire : `2027-03-02T19:00:00[Europe/Paris]` (heure locale + fuseau IANA) ;
 * - liste de dates : valeurs triées séparées par `,` ;
 * - rappels : délais en secondes triés, séparés par `,` (ex. `1800,54000`).
 */
object CodecTexte {

    private val FORMAT_HORAIRE = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss", Locale.ROOT)

    fun ecrire(m: Moment): String = when (m) {
        is Moment.Jour -> m.date.toString()
        // Format fixe, indépendant de la langue du téléphone (pas de chiffres localisés).
        is Moment.Horaire -> "${m.heureLocale.format(FORMAT_HORAIRE)}[${m.fuseau.id}]"
    }

    /** @throws IllegalArgumentException si le texte n'est pas une date écrite par [ecrire]. */
    fun lireMoment(texte: String): Moment {
        val crochet = texte.indexOf('[')
        return try {
            if (crochet < 0) {
                Moment.Jour(LocalDate.parse(texte))
            } else {
                require(texte.endsWith("]")) { "crochet non fermé" }
                Moment.Horaire(LocalDateTime.parse(texte.substring(0, crochet)), ZoneId.of(texte.substring(crochet + 1, texte.length - 1)))
            }
        } catch (e: java.time.DateTimeException) {
            throw IllegalArgumentException("Date illisible : $texte", e)
        }
    }

    fun ecrireMoments(dates: Set<Moment>): String = dates.sorted().joinToString(",") { ecrire(it) }

    fun lireMoments(texte: String): Set<Moment> =
        texte.split(',').filter { it.isNotBlank() }.map { lireMoment(it.trim()) }.toSet()

    fun ecrireRappels(rappels: Set<Rappel>): String = rappels.sorted().joinToString(",") { it.avant.seconds.toString() }

    fun lireRappels(texte: String): Set<Rappel> =
        texte.split(',').filter { it.isNotBlank() }.map { Rappel(Duration.ofSeconds(it.trim().toLong())) }.toSet()
}
