/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.3 / 205 (Diedrich Ehlerding) — la scelta del Followup-To nella
 * scrittura. La regola sta in data/FollowupInUscita.kt; qui solo la resa.
 *
 * Condivisa dal primo giorno fra le due schermate di scrittura (a pagine,
 * ComposeScreen; a pannelli, ComposePane in ThreePaneHome): sono gia' due
 * punti d'uso, la soglia oltre la quale questo progetto estrae.
 */
package org.openusenet.reader.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.openusenet.reader.R
import org.openusenet.reader.data.SceltaFollowup
import org.openusenet.reader.data.followupInUscita
import org.openusenet.reader.data.opzioniFollowup

@Composable
private fun etichettaScelta(scelta: SceltaFollowup): String = when (scelta) {
    SceltaFollowup.Nessuna -> stringResource(R.string.cmp_followup_scelta_nessuna)
    SceltaFollowup.Poster -> stringResource(R.string.cmp_followup_scelta_poster)
    is SceltaFollowup.Gruppo -> scelta.nome
}

/**
 * «Prosegui la discussione in: …» con il menu delle scelte. [gruppi] sono le
 * destinazioni vere del messaggio; [scelta] va gia' passata da
 * sceltaFollowupValida, cosi' lo schermo non mostra un gruppo uscito dal
 * crosspost.
 */
@Composable
fun SceltaFollowupTo(
    gruppi: List<String>,
    scelta: SceltaFollowup,
    onScelta: (SceltaFollowup) -> Unit,
) {
    var aperto by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.cmp_followup_scelta_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box {
            TextButton(onClick = { aperto = true }) {
                Text(etichettaScelta(scelta) + " ▾", style = MaterialTheme.typography.bodySmall)
            }
            DropdownMenu(expanded = aperto, onDismissRequest = { aperto = false }) {
                opzioniFollowup(gruppi).forEach { opzione ->
                    DropdownMenuItem(
                        text = { Text(etichettaScelta(opzione)) },
                        onClick = { onScelta(opzione); aperto = false },
                    )
                }
            }
        }
    }
}

/**
 * Una riga sempre visibile quando c'e' un Followup-To: nella vista a pagine la
 * scelta sta fra i dettagli ripiegabili, ma che cosa esce nel messaggio deve
 * vedersi senza aprire nulla. Nessuna riga se non si scrive niente.
 */
@Composable
fun RiepilogoFollowupTo(gruppi: List<String>, scelta: SceltaFollowup) {
    val valore = followupInUscita(scelta, gruppi) ?: return
    Text(
        if (scelta == SceltaFollowup.Poster) stringResource(R.string.cmp_followup_riepilogo_poster)
        else stringResource(R.string.cmp_followup_riepilogo_gruppo, valore),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}
