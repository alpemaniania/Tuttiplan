package com.mit3l.tuttiplan.core.modele

/**
 * Raison pour laquelle une donnée est refusée.
 *
 * Ce sont des **codes**, pas des phrases : l'app et le web les traduisent (français/anglais)
 * dans leurs propres fichiers de textes.
 */
enum class ErreurValidation {
    TITRE_VIDE,
    TITRE_TROP_LONG,
    DESCRIPTION_TROP_LONGUE,
    LIEU_TROP_LONG,
    UID_VIDE,
    FIN_AVANT_DEBUT,
    DEBUT_ET_FIN_DE_TYPES_DIFFERENTS,
    RECURRENCE_ID_DE_TYPE_DIFFERENT,
    EXCEPTION_AVEC_RECURRENCE,
    RRULE_INVALIDE,
    RRULE_FREQUENCE_TROP_ELEVEE,
    DATES_RECURRENCE_DE_TYPE_DIFFERENT,
    NOM_CALENDRIER_VIDE,
    NOM_CALENDRIER_TROP_LONG,
    COULEUR_INVALIDE,
    DELAI_RELANCE_NEGATIF,
    RAPPEL_INVALIDE,
    TROP_DE_RAPPELS,
    FIN_REPETITION_AVANT_DEBUT,
    AUCUN_JOUR_DE_REPETITION,
}

/** Donnée refusée : [erreur] dit pourquoi, pour afficher un message traduit. */
class DonneeInvalide(val erreur: ErreurValidation, detail: String? = null) :
    IllegalArgumentException(if (detail == null) erreur.name else "${erreur.name} : $detail")

internal fun verifier(condition: Boolean, erreur: ErreurValidation, detail: () -> String? = { null }) {
    if (!condition) throw DonneeInvalide(erreur, detail())
}
