package com.mit3l.tuttiplan.core

/**
 * Informations générales sur le projet, partagées par l'app et le serveur.
 * Premier élément du module `core` ; la logique métier arrive au jalon 1.
 */
object Projet {
    const val NOM = "Tuttiplan"

    /** Version de l'API entre l'app et le serveur : incrémentée à chaque changement incompatible. */
    const val VERSION_API = 1
}
