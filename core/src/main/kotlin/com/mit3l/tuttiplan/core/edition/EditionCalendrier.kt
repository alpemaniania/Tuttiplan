package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Fournisseur
import java.time.ZoneId
import java.util.UUID

/**
 * Couleurs proposées pour les agendas. Chacune a un nom (lu par TalkBack, traduit par
 * l'app) : on ne choisit jamais une couleur seulement à l'œil.
 */
enum class CouleurAgenda(val hex: String) {
    BLEU("#1E88E5"),
    SARCELLE("#00897B"),
    VERT("#43A047"),
    OLIVE("#827717"),
    JAUNE("#FDD835"),
    ORANGE("#FB8C00"),
    ROUGE("#E53935"),
    ROSE("#D81B60"),
    VIOLET("#8E24AA"),
    INDIGO("#3949AB"),
    MARRON("#6D4C41"),
    GRIS("#757575"),
    ;

    companion object {
        /** Couleur de la palette, ou null pour une couleur venue d'ailleurs (agenda importé). */
        fun depuis(hex: String): CouleurAgenda? = entries.firstOrNull { it.hex.equals(hex, ignoreCase = true) }

        /** Première couleur pas encore prise, pour qu'un nouvel agenda se distingue des autres. */
        fun suivante(existants: Collection<Calendrier>): CouleurAgenda {
            val prises = existants.mapNotNull { depuis(it.couleur) }.toSet()
            return entries.firstOrNull { it !in prises } ?: entries[existants.size % entries.size]
        }
    }
}

/** Contenu du dialogue de création ou de modification d'un agenda. */
data class BrouillonCalendrier(val nom: String, val couleur: String) {

    fun erreurs(): List<ErreurValidation> = buildList {
        val n = nom.trim()
        if (n.isEmpty()) add(ErreurValidation.NOM_CALENDRIER_VIDE)
        if (n.length > NOM_MAX) add(ErreurValidation.NOM_CALENDRIER_TROP_LONG)
    }

    /** Nouvel agenda local (stocké sur le téléphone). */
    fun creer(id: UUID, proprietaireId: UUID, fuseau: ZoneId): Calendrier {
        require(erreurs().isEmpty()) { "Brouillon invalide : ${erreurs()}" }
        return Calendrier(
            id = id,
            proprietaireId = proprietaireId,
            fournisseur = Fournisseur.TUTTIPLAN,
            nom = nom.trim(),
            couleur = couleur,
            fuseauParDefaut = fuseau,
        )
    }

    /** [base] renommé et recoloré ; le reste (fournisseur, synchronisation…) ne change pas. */
    fun appliquerA(base: Calendrier): Calendrier {
        require(erreurs().isEmpty()) { "Brouillon invalide : ${erreurs()}" }
        return base.copy(nom = nom.trim(), couleur = couleur)
    }

    companion object {
        const val NOM_MAX = 100

        fun nouveau(existants: Collection<Calendrier>) = BrouillonCalendrier("", CouleurAgenda.suivante(existants).hex)

        fun depuis(calendrier: Calendrier) = BrouillonCalendrier(calendrier.nom, calendrier.couleur)

        /** On garde toujours au moins un agenda, sinon on ne pourrait plus créer d'événement. */
        fun peutSupprimer(nombreAgendas: Int): Boolean = nombreAgendas > 1
    }
}
