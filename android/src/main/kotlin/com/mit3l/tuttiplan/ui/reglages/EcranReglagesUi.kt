package com.mit3l.tuttiplan.ui.reglages

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.donnees.Theme
import com.mit3l.tuttiplan.ui.commun.BarreAvecRetour
import com.mit3l.tuttiplan.ui.commun.ChampChoix
import com.mit3l.tuttiplan.ui.commun.DialogueChoix
import com.mit3l.tuttiplan.ui.commun.LigneRadio
import com.mit3l.tuttiplan.ui.commun.MessageErreur

/** Écran « Réglages » : apparence (thème, couleurs) et agenda des nouveaux événements. */
@Composable
fun EcranReglagesUi(viewModel: ReglagesViewModel, retour: () -> Unit) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    var choisirAgenda by rememberSaveable { mutableStateOf(false) }
    Scaffold(topBar = { BarreAvecRetour(stringResource(R.string.ecran_reglages), retour) }) { marges ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(marges)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (etat.chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (etat.echec) MessageErreur(stringResource(R.string.reglage_non_enregistre))

            Section(stringResource(R.string.section_apparence))
            Text(stringResource(R.string.champ_theme), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
            Column(Modifier.selectableGroup()) {
                Theme.entries.forEach { t ->
                    LigneRadio(nomTheme(t), etat.reglages.theme == t) { viewModel.changerTheme(t) }
                }
            }
            // Couleurs tirées du fond d'écran : seulement à partir d'Android 12.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                LigneInterrupteur(
                    titre = stringResource(R.string.couleurs_dynamiques),
                    detail = stringResource(R.string.couleurs_dynamiques_detail),
                    actif = etat.reglages.couleursDynamiques,
                    changer = viewModel::changerCouleursDynamiques,
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Section(stringResource(R.string.section_agenda))
            ChampChoix(stringResource(R.string.agenda_nouveaux_evenements), etat.agendaParDefaut?.nom.orEmpty()) { choisirAgenda = true }
        }
    }
    val actuel = etat.agendaParDefaut
    if (choisirAgenda && actuel != null) {
        val noms = etat.calendriers.associate { it.id to it.nom }
        DialogueChoix(
            titre = stringResource(R.string.agenda_nouveaux_evenements),
            options = etat.calendriers.map { it.id },
            initial = actuel.id,
            nom = { noms[it].orEmpty() },
            choisir = { id -> viewModel.choisirAgendaParDefaut(id); choisirAgenda = false },
            annuler = { choisirAgenda = false },
        )
    }
}

@Composable
private fun Section(titre: String) {
    Text(
        titre,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** Toute la ligne est l'interrupteur (cible tactile large, lue « Titre, détail, interrupteur, activé »). */
@Composable
private fun LigneInterrupteur(titre: String, detail: String, actif: Boolean, changer: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = actif, role = Role.Switch, onValueChange = changer)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titre, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = actif, onCheckedChange = null)
    }
}

@Composable
private fun nomTheme(t: Theme): String = stringResource(
    when (t) {
        Theme.SYSTEME -> R.string.theme_systeme
        Theme.CLAIR -> R.string.theme_clair
        Theme.SOMBRE -> R.string.theme_sombre
    },
)
