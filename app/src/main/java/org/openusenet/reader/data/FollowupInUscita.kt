/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.3 / 205 (Diedrich Ehlerding, Usenet, 20/12/2026; Dave Royal in
 * wishlist dalla 1.4) — IL FOLLOWUP-TO CHE SCRIVE NeReO.
 *
 * Dalla 1.4 NeReO legge e rispetta il `Followup-To` degli altri
 * (ThreadFlatten.destinazioneRisposta), ma non ne scriveva mai uno; e a mano
 * non si puo', perche' `followup-to` e' fra le intestazioni riservate
 * (IntestazioniPersonalizzate.RISERVATE, audit della 1.2.12). Diedrich: un
 * crosspost che porta la discussione in UN gruppo, o «Followup-To: poster»
 * per dire che non si prosegue in pubblico.
 *
 * Piano A di Marco: una scelta GUIDATA, non un campo di testo. Si sceglie fra
 * i gruppi su cui il messaggio esce davvero, oppure «poster». NeReO scrive
 * l'intestazione da se': niente errori di battitura, e la riservatezza delle
 * intestazioni di controllo resta com'e'.
 *
 * RFC 5536 §3.2.6: il valore e' una lista di gruppi oppure la parola
 * `poster`. Limiti dichiarati, voluti:
 *  - un solo gruppo (la norma ne ammette piu' d'uno);
 *  - solo un gruppo che sta nei `Newsgroups` del messaggio (indicarne uno
 *    fuori era il piano C, scartato);
 *  - un gruppo ha senso solo se i gruppi sono piu' d'uno: con uno solo
 *    «prosegui li'» e' cio' che succede comunque.
 *
 * Kotlin puro, provato in FollowupInUscitaTest. La usano tutte e due le
 * schermate di scrittura (per le opzioni) e postArticle (per l'intestazione):
 * se il crosspost cambia dopo la scelta, e' qui che la scelta decade.
 */
package org.openusenet.reader.data

sealed interface SceltaFollowup {
    /** Nessuna indicazione: il messaggio esce senza `Followup-To`, come sempre. */
    data object Nessuna : SceltaFollowup

    /** `Followup-To: poster` — chi risponde e' pregato di farlo per posta. */
    data object Poster : SceltaFollowup

    /** La discussione prosegue in [nome], uno dei gruppi del messaggio. */
    data class Gruppo(val nome: String) : SceltaFollowup
}

/**
 * Il valore dell'intestazione `Followup-To`, o null se non va scritta.
 *
 * [gruppi] sono i gruppi su cui il messaggio esce davvero (la riga
 * `Newsgroups:`). Un [SceltaFollowup.Gruppo] che non c'e' piu' fra quelli, o
 * con un gruppo solo, non scrive niente: meglio nessuna indicazione che una
 * indicazione verso un gruppo dove il messaggio non e'.
 */
fun followupInUscita(scelta: SceltaFollowup, gruppi: List<String>): String? =
    when (scelta) {
        SceltaFollowup.Nessuna -> null
        SceltaFollowup.Poster -> "poster"
        is SceltaFollowup.Gruppo -> {
            val nome = scelta.nome.trim()
            val validi = gruppi.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            validi.takeIf { it.size > 1 }?.firstOrNull { it.equals(nome, ignoreCase = true) }
        }
    }

/** Le scelte da offrire: nessuna, i gruppi (se piu' d'uno), poster. */
fun opzioniFollowup(gruppi: List<String>): List<SceltaFollowup> {
    val validi = gruppi.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    return buildList {
        add(SceltaFollowup.Nessuna)
        if (validi.size > 1) validi.forEach { add(SceltaFollowup.Gruppo(it)) }
        add(SceltaFollowup.Poster)
    }
}

/**
 * La scelta che vale ADESSO, con i gruppi di adesso. Se l'utente ha scelto un
 * gruppo e poi l'ha tolto dal crosspost, la scelta torna a «nessuna»: lo
 * schermo non deve promettere un `Followup-To` che l'invio non scrivera'.
 */
fun sceltaFollowupValida(scelta: SceltaFollowup, gruppi: List<String>): SceltaFollowup =
    if (scelta is SceltaFollowup.Gruppo && followupInUscita(scelta, gruppi) == null) SceltaFollowup.Nessuna
    else scelta
