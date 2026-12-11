package com.mit3l.tuttiplan.ui.evenement

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mit3l.tuttiplan.R
import com.mit3l.tuttiplan.core.edition.Brouillon
import com.mit3l.tuttiplan.core.modele.Categorie
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.ui.commun.Couleurs
import com.mit3l.tuttiplan.ui.commun.Libelles
import java.time.Duration

const val TAG_CHAMP_TITRE = "champ-titre"
const val TAG_CHAMP_LIEU = "champ-lieu"

/** Rappels proposés pour un événement à heure fixe. */
private val RAPPELS_HORAIRE = listOf(0L, 5L, 10L, 15L, 30L, 60L, 120L, 24 * 60L, 2 * 24 * 60L, 7 * 24 * 60L)
    .map { Rappel(Duration.ofMinutes(it)) }

/** Rappels proposés pour une journée entière : la veille à 9 h ou 18 h, 2 jours ou 1 semaine avant à 9 h. */
private val RAPPELS_JOURNEE = listOf(15L, 6L, 2 * 24 + 15L, 7 * 24 + 15L).map { Rappel(Duration.ofHours(it)) }

/** Ce qui est ouvert par-dessus le formulaire. */
private enum class Selecteur { DATE_DEBUT, HEURE_DEBUT, DATE_FIN, HEURE_FIN, FUSEAU, REPETITION }

/**
 * Création ou modification d'un événement. [fermer] : quitter sans enregistrer ;
 * [termine] : appelé une fois l'enregistrement fait.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranFormulaireUi(viewModel: FormulaireViewModel, fermer: () -> Unit, termine: () -> Unit) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val libelles = Libelles(LocalContext.current)
    val pret = etat as? EtatFormulaire.Pret
    var confirmerAbandon by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pret?.termine) { if (pret?.termine == true) termine() }
    val quitter: () -> Unit = {
        if (pret?.modifie == true) {
            confirmerAbandon = true
        } else {
            fermer()
        }
    }
    BackHandler(enabled = pret?.modifie == true) { confirmerAbandon = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (pret?.creation == false) R.string.formulaire_modifier else R.string.action_nouvel_evenement)) },
                navigationIcon = {
                    IconButton(onClick = quitter) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_fermer)) }
                },
                actions = {
                    if (pret != null) {
                        TextButton(onClick = viewModel::enregistrer, enabled = !pret.enCours) { Text(stringResource(R.string.action_enregistrer)) }
                    }
                },
            )
        },
    ) { marges ->
        Box(Modifier.fillMaxSize().padding(marges)) {
            when (val e = etat) {
                EtatFormulaire.Chargement -> LinearProgressIndicator(Modifier.fillMaxWidth())
                EtatFormulaire.Introuvable -> Text(
                    stringResource(R.string.evenement_introuvable),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(24.dp),
                )
                is EtatFormulaire.Pret -> Formulaire(e, libelles, viewModel::modifier)
            }
        }
    }

    if (pret != null && pret.portees.isNotEmpty()) {
        DialoguePortee(stringResource(R.string.portee_titre_modifier), pret.portees, viewModel::choisirPortee, viewModel::annulerQuestion)
    }
    if (confirmerAbandon) {
        AlertDialog(
            onDismissRequest = { confirmerAbandon = false },
            title = { Text(stringResource(R.string.abandonner_titre)) },
            text = { Text(stringResource(R.string.abandonner_texte)) },
            confirmButton = {
                TextButton(onClick = { confirmerAbandon = false; fermer() }) { Text(stringResource(R.string.action_abandonner)) }
            },
            dismissButton = { TextButton(onClick = { confirmerAbandon = false }) { Text(stringResource(R.string.action_continuer)) } },
        )
    }
}

@Composable
private fun Formulaire(etat: EtatFormulaire.Pret, libelles: Libelles, modifier: ((Brouillon) -> Brouillon) -> Unit) {
    val b = etat.brouillon
    val erreurs = etat.erreurs
    var selecteur by rememberSaveable { mutableStateOf<Selecteur?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (etat.echec) MessageErreur(stringResource(R.string.enregistrement_impossible))

        val erreurTitre = erreurs.firstOrNull { it == ErreurValidation.TITRE_VIDE || it == ErreurValidation.TITRE_TROP_LONG }
        OutlinedTextField(
            value = b.titre,
            onValueChange = { v -> modifier { it.copy(titre = v) } },
            label = { Text(stringResource(R.string.champ_titre)) },
            isError = erreurTitre != null,
            supportingText = erreurTitre?.let { e -> { Text(stringResource(messageErreur(e))) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag(TAG_CHAMP_TITRE),
        )

        // « Toute la journée » : toute la ligne est un interrupteur pour TalkBack.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = b.journeeEntiere, role = Role.Switch, onValueChange = { oui -> modifier { it.avecJourneeEntiere(oui) } })
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.toute_la_journee), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = b.journeeEntiere, onCheckedChange = null)
        }

        LigneDateHeure(
            etiquette = stringResource(R.string.champ_debut),
            date = libelles.dateCourte(b.dateDebut),
            heure = if (b.journeeEntiere) null else libelles.heure(b.heureDebut),
            choisirDate = { selecteur = Selecteur.DATE_DEBUT },
            choisirHeure = { selecteur = Selecteur.HEURE_DEBUT },
        )
        LigneDateHeure(
            etiquette = stringResource(R.string.champ_fin),
            date = libelles.dateCourte(b.dateFin),
            heure = if (b.journeeEntiere) null else libelles.heure(b.heureFin),
            choisirDate = { selecteur = Selecteur.DATE_FIN },
            choisirHeure = { selecteur = Selecteur.HEURE_FIN },
        )
        if (ErreurValidation.FIN_AVANT_DEBUT in erreurs) MessageErreur(stringResource(R.string.erreur_fin_avant_debut))

        val instant = b.debut.versInstant(b.fuseau)
        if (!b.journeeEntiere) {
            ChampChoix(stringResource(R.string.champ_fuseau), libelles.fuseau(b.fuseau, instant)) { selecteur = Selecteur.FUSEAU }
        }
        ChampChoix(stringResource(R.string.champ_repetition), libelles.repetition(b.repetition)) { selecteur = Selecteur.REPETITION }
        erreurs.filter { it == ErreurValidation.AUCUN_JOUR_DE_REPETITION || it == ErreurValidation.FIN_REPETITION_AVANT_DEBUT }
            .forEach { MessageErreur(stringResource(messageErreur(it))) }

        Rappels(b, libelles, modifier)
        if (ErreurValidation.TROP_DE_RAPPELS in erreurs) MessageErreur(stringResource(R.string.erreur_trop_de_rappels))

        val erreurLieu = ErreurValidation.LIEU_TROP_LONG.takeIf { it in erreurs }
        OutlinedTextField(
            value = b.lieu,
            onValueChange = { v -> modifier { it.copy(lieu = v) } },
            label = { Text(stringResource(R.string.champ_lieu)) },
            isError = erreurLieu != null,
            supportingText = erreurLieu?.let { e -> { Text(stringResource(messageErreur(e))) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag(TAG_CHAMP_LIEU),
        )

        ChoixAgenda(etat, modifier)
        ChoixCategorie(b.categorie, libelles) { c -> modifier { it.copy(categorie = c) } }

        val erreurDescription = ErreurValidation.DESCRIPTION_TROP_LONGUE.takeIf { it in erreurs }
        OutlinedTextField(
            value = b.description,
            onValueChange = { v -> modifier { it.copy(description = v) } },
            label = { Text(stringResource(R.string.champ_description)) },
            isError = erreurDescription != null,
            supportingText = erreurDescription?.let { e -> { Text(stringResource(messageErreur(e))) } },
            minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.size(24.dp))
    }

    when (selecteur) {
        Selecteur.DATE_DEBUT -> DialogueDate(b.dateDebut, { d -> modifier { it.avecDebut(d) }; selecteur = null }, { selecteur = null })
        Selecteur.HEURE_DEBUT -> DialogueHeure(b.heureDebut, { h -> modifier { it.avecDebut(it.dateDebut, h) }; selecteur = null }, { selecteur = null })
        Selecteur.DATE_FIN -> DialogueDate(b.dateFin, { d -> modifier { it.avecFin(d) }; selecteur = null }, { selecteur = null })
        Selecteur.HEURE_FIN -> DialogueHeure(b.heureFin, { h -> modifier { it.avecFin(it.dateFin, h) }; selecteur = null }, { selecteur = null })
        Selecteur.FUSEAU -> DialogueFuseau(b.fuseau, b.debut.versInstant(b.fuseau), libelles, { z -> modifier { it.copy(fuseau = z) }; selecteur = null }, { selecteur = null })
        Selecteur.REPETITION -> DialogueRepetition(b.repetition, b.dateDebut, libelles, { r -> modifier { it.copy(repetition = r) }; selecteur = null }, { selecteur = null })
        null -> Unit
    }
}

/** Message d'erreur annoncé par TalkBack dès qu'il apparaît. */
@Composable
private fun MessageErreur(texte: String) {
    Text(
        texte,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            error(texte)
        },
    )
}

/**
 * Champ qui ouvre un choix (date, heure, répétition…) : l'étiquette en petit, la valeur dessous.
 * TalkBack lit « Début, mer. 10 mars 2027, bouton ».
 */
@Composable
fun ChampChoix(etiquette: String, valeur: String, modifier: Modifier = Modifier, ouvrir: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = ouvrir)
            .padding(vertical = 8.dp, horizontal = 4.dp),
    ) {
        Text(etiquette, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valeur, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LigneDateHeure(etiquette: String, date: String, heure: String?, choisirDate: () -> Unit, choisirHeure: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChampChoix(etiquette, date, Modifier.weight(1f), choisirDate)
        // L'heure a la même étiquette (« Début ») : TalkBack la lit aussi.
        if (heure != null) ChampChoix(etiquette, heure, Modifier.weight(0.6f), choisirHeure)
    }
}

@Composable
private fun Rappels(b: Brouillon, libelles: Libelles, modifier: ((Brouillon) -> Brouillon) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.champ_rappels), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        if (b.rappels.isEmpty()) Text(stringResource(R.string.rappel_aucun), style = MaterialTheme.typography.bodyMedium)
        b.rappels.sorted().forEach { r ->
            val texte = libelles.rappel(r, b.journeeEntiere)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(texte, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { modifier { it.copy(rappels = it.rappels - r) } }) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_retirer_rappel, texte))
                }
            }
        }
        if (b.rappels.size < Rappel.MAX_PAR_EVENEMENT) {
            val proposes = (if (b.journeeEntiere) RAPPELS_JOURNEE else RAPPELS_HORAIRE).filterNot { it in b.rappels }
            Box {
                TextButton(onClick = { menu = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_ajouter_rappel))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    proposes.forEach { r ->
                        DropdownMenuItem(
                            text = { Text(libelles.rappel(r, b.journeeEntiere)) },
                            onClick = { menu = false; modifier { it.copy(rappels = it.rappels + r) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoixAgenda(etat: EtatFormulaire.Pret, modifier: ((Brouillon) -> Brouillon) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val actuel = etat.calendriers.firstOrNull { it.id == etat.brouillon.calendrierId }
    Box {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PastilleCouleur(actuel?.couleur)
            Spacer(Modifier.width(8.dp))
            ChampChoix(stringResource(R.string.champ_agenda), actuel?.nom.orEmpty()) { menu = true }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            etat.calendriers.forEach { c ->
                DropdownMenuItem(
                    text = { Text(c.nom) },
                    leadingIcon = { PastilleCouleur(c.couleur) },
                    onClick = { menu = false; modifier { it.copy(calendrierId = c.id) } },
                )
            }
        }
    }
}

@Composable
private fun PastilleCouleur(hex: String?) {
    Box(Modifier.size(16.dp).clip(CircleShape).background(Couleurs.agenda(hex)))
}

@Composable
private fun ChoixCategorie(actuelle: Categorie?, libelles: Libelles, choisir: (Categorie?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ChampChoix(stringResource(R.string.champ_categorie), libelles.categorie(actuelle)) { menu = true }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            (listOf<Categorie?>(null) + Categorie.entries).forEach { c ->
                DropdownMenuItem(text = { Text(libelles.categorie(c)) }, onClick = { menu = false; choisir(c) })
            }
        }
    }
}
