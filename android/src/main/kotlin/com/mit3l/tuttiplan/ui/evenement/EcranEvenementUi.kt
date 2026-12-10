package com.mit3l.tuttiplan.ui.evenement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mit3l.tuttiplan.Conteneur
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import com.mit3l.tuttiplan.ui.EcranEvenement
import com.mit3l.tuttiplan.ui.commun.BarreAvecRetour
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.util.UUID

/** État du chargement d'un événement. */
private sealed interface Chargement {
    data object EnCours : Chargement
    data object Introuvable : Chargement
    data class Trouve(val evenement: Evenement) : Chargement
}

/**
 * Détail d'une occurrence, en lecture seule pour l'instant (modification et suppression
 * arrivent avec le formulaire).
 */
@Composable
fun EcranEvenementUi(cle: EcranEvenement, conteneur: Conteneur, retour: () -> Unit) {
    val chargement by produceState<Chargement>(Chargement.EnCours, cle) {
        value = runCatching { conteneur.depot.evenement(UUID.fromString(cle.id)) }.getOrNull()
            ?.let { Chargement.Trouve(it) } ?: Chargement.Introuvable
    }
    val libelles = Libelles(LocalContext.current)
    val fuseau = conteneur.fuseau()

    Scaffold(topBar = { BarreAvecRetour("", retour) }) { marges ->
        Column(
            modifier = Modifier.fillMaxSize().padding(marges).padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val c = chargement) {
                Chargement.EnCours -> Text(stringResource(R.string.chargement))
                Chargement.Introuvable -> Text(stringResource(R.string.evenement_introuvable), style = MaterialTheme.typography.bodyLarge)
                is Chargement.Trouve -> {
                    val e = c.evenement
                    val debut = CodecTexte.lireMoment(cle.debut)
                    val fin = CodecTexte.lireMoment(cle.fin)
                    Text(e.titre, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text(libelles.jour(libelles.dateLocale(debut, fuseau)), style = MaterialTheme.typography.bodyLarge)
                    Text(libelles.horaire(debut, fin, fuseau), style = MaterialTheme.typography.bodyLarge)
                    if (e.estSerie || e.estException) Text(stringResource(R.string.evenement_repete), style = MaterialTheme.typography.bodyMedium)
                    e.lieu?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    e.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
