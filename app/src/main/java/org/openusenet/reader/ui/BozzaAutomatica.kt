/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader.ui

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.openusenet.reader.App
import org.openusenet.reader.R
import org.openusenet.reader.data.Draft

/*
 * 1.7.5 / 207 (Marco, 27/12/2026) — LA BOZZA AUTOMATICA, IN UN POSTO SOLO.
 *
 * Dalla 1.5.1 la bozza si salvava da sola, ma il meccanismo stava dentro
 * ComposeScreen: la vista a pannelli non l'ha mai avuto, e li' tornare alle
 * discussioni buttava il testo senza una domanda. Estratto, non ricopiato:
 * lo usano tutte e due le schermate di scrittura.
 *
 *  - DECISIONE: GuardiaBozza (T1, T2, T3), invariata.
 *  - DEBOUNCE: 1,5 s dopo l'ultima modifica. `collectLatest` annulla l'attesa
 *    precedente a ogni carattere: e' il debounce senza l'API sperimentale.
 *  - USCITA: ON_STOP (secondo piano) e chiusura della schermata o del pannello,
 *    lanciando su `appScope`: lo scope di chi scrive muore con lui, e una
 *    scrittura sospesa li' potrebbe non arrivare mai.
 *  - MUTEX: salvataggio, invio e «Scarta» passano dallo stesso lucchetto.
 *    Senza, un salvataggio in volo potrebbe finire DOPO la cancellazione della
 *    bozza e farla risorgere (T2).
 *
 * Senza un gruppo di destinazione (`groupId` 0) non si salva nulla.
 */
class BozzaAutomatica(
    idIniziale: Long,
    private val scrivi: suspend (Draft) -> Long,
    private val cancella: suspend (Long) -> Unit,
    /** Il messaggio com'e' adesso; l'id lo mette questa classe. */
    private val leggi: () -> Draft,
) {
    private val guardia = GuardiaBozza()
    private val lucchetto = Mutex()

    @Volatile
    private var id = idIniziale

    /** Cio' che l'attesa osserva. */
    fun contenuto(): Pair<String, String> = leggi().let { it.subject to it.body }

    /** Il riferimento e' cio' che l'apertura ha generato, prima di ogni modifica (T1). */
    fun aperta() {
        val (oggetto, corpo) = contenuto()
        guardia.fissaIniziale(oggetto, corpo, esisteGia = id > 0)
    }

    /** Salva se la guardia lo consente; true se la bozza e' al sicuro. */
    suspend fun salvaSeServe(): Boolean = lucchetto.withLock {
        val (oggetto, corpo) = contenuto()
        guardia.deveSalvare(oggetto, corpo) && salvaOra()
    }

    /** Il pulsante «Salva bozza»: salva anche un testo non toccato. */
    suspend fun salva(): Boolean = lucchetto.withLock { !guardia.chiusa && salvaOra() }

    /**
     * Parte l'invio (T2): da qui l'autosalvataggio e' fermo. Il testo va prima
     * al sicuro, cosi' se la rete cade resta in Bozze.
     */
    suspend fun invioParte() {
        guardia.chiudi()
        lucchetto.withLock { salvaOra() }
    }

    /** L'invio non e' andato: la bozza torna a proteggere il testo. */
    fun invioFallito() = guardia.riapri()

    /** Spedito o scartato (T3): la bozza sparisce e non torna. */
    suspend fun elimina() {
        guardia.chiudi()
        lucchetto.withLock { runCatching { cancella(id) } }
    }

    private suspend fun salvaOra(): Boolean {
        val d = leggi()
        if (d.groupId <= 0) return false
        val nuovo = runCatching { scrivi(d.copy(id = id)) }.getOrDefault(0L)
        if (nuovo <= 0) return false
        id = nuovo
        guardia.segnaSalvata()
        return true
    }
}

/**
 * Tiene [bozza] al sicuro finche' chi la chiama e' a schermo, e quando ne esce.
 * [avvisaUscendo]: un avviso breve «Bozza salvata» alla chiusura (pannelli).
 */
@Composable
fun SalvaBozzaDaSola(bozza: BozzaAutomatica, pronta: Boolean, avvisaUscendo: Boolean = false) {
    val app = LocalContext.current.applicationContext as? App
    val avviso = stringResource(R.string.cmp_draft_saved)

    LaunchedEffect(bozza, pronta) {
        if (!pronta) return@LaunchedEffect
        bozza.aperta()
        snapshotFlow { bozza.contenuto() }.collectLatest {
            delay(1500)
            bozza.salvaSeServe()
        }
    }

    val cicloDiVita = LocalLifecycleOwner.current
    DisposableEffect(bozza, cicloDiVita) {
        val osservatore = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_STOP) app?.appScope?.launch { bozza.salvaSeServe() }
        }
        cicloDiVita.lifecycle.addObserver(osservatore)
        onDispose {
            cicloDiVita.lifecycle.removeObserver(osservatore)
            app?.appScope?.launch {
                if (bozza.salvaSeServe() && avvisaUscendo) withContext(Dispatchers.Main) {
                    Toast.makeText(app, avviso, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

/** «Scarta» chiede conferma: con il salvataggio automatico e' l'unico modo di perdere il testo. */
@Composable
fun DialogoScartaBozza(onScarta: () -> Unit, onAnnulla: () -> Unit) {
    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text(stringResource(R.string.cmp_discard_title)) },
        text = { Text(stringResource(R.string.cmp_discard_body)) },
        confirmButton = { TextButton(onClick = onScarta) { Text(stringResource(R.string.cmp_discard_ok)) } },
        dismissButton = { TextButton(onClick = onAnnulla) { Text(stringResource(R.string.common_cancel)) } },
    )
}
