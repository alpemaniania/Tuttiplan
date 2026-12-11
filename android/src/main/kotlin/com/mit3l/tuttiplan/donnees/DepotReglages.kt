package com.mit3l.tuttiplan.donnees

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.Instant
import java.util.UUID

/** Clair ou sombre. */
enum class Theme { SYSTEME, CLAIR, SOMBRE }

/**
 * Réglages propres à ce téléphone (pas synchronisés).
 *
 * @property couleursDynamiques couleurs tirées du fond d'écran (Android 12 et plus).
 * @property agendaParDefaut agenda proposé pour un nouvel événement (null = le premier).
 * @property agendasMasques agendas dont les événements ne sont pas affichés.
 * @property notificationsDemandees l'autorisation d'afficher des notifications a déjà été demandée
 *   (on ne la redemande pas d'office, un bandeau propose de l'activer).
 * @property bandeauNotificationsMasque l'utilisateur a fermé ce bandeau.
 */
data class Reglages(
    val theme: Theme = Theme.SYSTEME,
    val couleursDynamiques: Boolean = true,
    val agendaParDefaut: UUID? = null,
    val agendasMasques: Set<UUID> = emptySet(),
    val notificationsDemandees: Boolean = false,
    val bandeauNotificationsMasque: Boolean = false,
)

/**
 * Lit et enregistre les [Reglages] dans un petit fichier privé de l'app
 * (`files/datastore/reglages.preferences_pb`).
 *
 * Un fichier abîmé ou une valeur inconnue ne bloque jamais l'app : on revient aux valeurs par défaut.
 */
class DepotReglages(private val store: DataStore<Preferences>) {

    val reglages: Flow<Reglages> = store.data
        .catch { e ->
            if (e !is IOException) throw e
            Log.w(TAG, "Réglages illisibles, valeurs par défaut", e)
            emit(emptyPreferences())
        }
        .map { p ->
            Reglages(
                theme = p[THEME]?.let { nom -> Theme.entries.firstOrNull { it.name == nom } } ?: Theme.SYSTEME,
                couleursDynamiques = p[COULEURS_DYNAMIQUES] ?: true,
                agendaParDefaut = p[AGENDA_PAR_DEFAUT]?.let(::uuidOuNull),
                agendasMasques = p[AGENDAS_MASQUES].orEmpty().mapNotNull(::uuidOuNull).toSet(),
                notificationsDemandees = p[NOTIFICATIONS_DEMANDEES] ?: false,
                bandeauNotificationsMasque = p[BANDEAU_NOTIFICATIONS_MASQUE] ?: false,
            )
        }

    suspend fun changerTheme(theme: Theme) {
        store.edit { it[THEME] = theme.name }
    }

    suspend fun changerCouleursDynamiques(actives: Boolean) {
        store.edit { it[COULEURS_DYNAMIQUES] = actives }
    }

    suspend fun choisirAgendaParDefaut(id: UUID) {
        store.edit { it[AGENDA_PAR_DEFAUT] = id.toString() }
    }

    /** Affiche ou masque les événements de l'agenda [id]. */
    suspend fun afficherAgenda(id: UUID, visible: Boolean) {
        store.edit { p ->
            val masques = p[AGENDAS_MASQUES].orEmpty()
            p[AGENDAS_MASQUES] = if (visible) masques - id.toString() else masques + id.toString()
        }
    }

    /** Un agenda supprimé ne doit plus apparaître dans les réglages. */
    suspend fun oublierAgenda(id: UUID) {
        store.edit { p ->
            p[AGENDAS_MASQUES] = p[AGENDAS_MASQUES].orEmpty() - id.toString()
            if (p[AGENDA_PAR_DEFAUT] == id.toString()) p.remove(AGENDA_PAR_DEFAUT)
        }
    }

    suspend fun noterNotificationsDemandees() {
        store.edit { it[NOTIFICATIONS_DEMANDEES] = true }
    }

    suspend fun masquerBandeauNotifications() {
        store.edit { it[BANDEAU_NOTIFICATIONS_MASQUE] = true }
    }

    /** Instant jusqu'où les rappels ont été traités (voir `Rappels.planifier`), null au premier lancement. */
    suspend fun repereRappels(): Instant? = reglagesBruts().let { p -> p[REPERE_RAPPELS]?.let(Instant::ofEpochMilli) }

    suspend fun noterRepereRappels(repere: Instant) {
        store.edit { it[REPERE_RAPPELS] = repere.toEpochMilli() }
    }

    private suspend fun reglagesBruts(): Preferences = runCatching { store.data.first() }.getOrElse {
        if (it !is IOException) throw it
        emptyPreferences()
    }

    private fun uuidOuNull(texte: String): UUID? = runCatching { UUID.fromString(texte) }.getOrNull()

    companion object {
        private const val TAG = "DepotReglages"
        const val NOM_FICHIER = "reglages"

        private val THEME = stringPreferencesKey("theme")
        private val COULEURS_DYNAMIQUES = booleanPreferencesKey("couleurs_dynamiques")
        private val AGENDA_PAR_DEFAUT = stringPreferencesKey("agenda_par_defaut")
        private val AGENDAS_MASQUES = stringSetPreferencesKey("agendas_masques")
        private val NOTIFICATIONS_DEMANDEES = booleanPreferencesKey("notifications_demandees")
        private val BANDEAU_NOTIFICATIONS_MASQUE = booleanPreferencesKey("bandeau_notifications_masque")
        private val REPERE_RAPPELS = longPreferencesKey("repere_rappels")

        /**
         * À n'ouvrir qu'une fois par fichier dans toute l'app (règle de DataStore).
         * Les tests passent leur propre [portee] pour l'arrêter à la fin.
         */
        fun ouvrir(
            context: Context,
            nomFichier: String = NOM_FICHIER,
            portee: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        ): DepotReglages = DepotReglages(
            PreferenceDataStoreFactory.create(
                scope = portee,
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { context.applicationContext.preferencesDataStoreFile(nomFichier) },
            ),
        )
    }
}
