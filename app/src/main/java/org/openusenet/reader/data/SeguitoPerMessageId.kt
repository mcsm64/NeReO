/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader.data

import org.openusenet.reader.thread.Threader

/**
 * 1.6.6 / 197 (BIG Umberto, prova del 25/11 su quattro server) — IL SEGUITO
 * SEGUE IL MESSAGE-ID, come il letto.
 *
 * Fino alla 197 «Segui» e «Non seguire» cambiavano solo le righe del gruppo
 * aperto, su quel server; fra server il seguito passava soltanto all'arrivo e
 * solo alle risposte (dalle References), quindi la radice di una discussione
 * arrivata su un altro server non lo ereditava mai. Ora:
 *  - Segui / Non seguire valgono per le copie dei messaggi della discussione e
 *    per ogni riga, su qualunque server, le cui References contengono la sua
 *    radice ([radiciDiscussione]): anche le risposte che esistono solo altrove;
 *  - all'arrivo un messaggio eredita il seguito anche dalla propria copia, non
 *    solo dai messaggi a cui risponde ([ereditaSeguito]).
 */

/** Una riga della discussione: Message-ID e References. */
data class MessaggioRiferimenti(val messageId: String, val references: String)

/**
 * Le radici della discussione: per ogni riga, il primo id delle References
 * (la radice, che il threader tiene sempre); per chi non ha References, il
 * proprio Message-ID. Di solito una sola.
 */
fun radiciDiscussione(righe: List<MessaggioRiferimenti>): Set<String> =
    righe.mapNotNull { r ->
        Threader.idNelleReferences(r.references).firstOrNull() ?: r.messageId.takeIf { it.isNotBlank() }
    }.toSet()

/**
 * All'arrivo: nasce seguito chi ha fra i [seguiti] (Message-ID seguiti in
 * qualunque gruppo e server) la propria copia o un messaggio a cui risponde.
 * Chi e' gia' seguito resta tale: si aggiunge, non si toglie.
 */
fun ereditaSeguito(articoli: List<Article>, seguiti: Set<String>): List<Article> {
    if (seguiti.isEmpty()) return articoli
    return articoli.map { a ->
        if (a.watched) a
        else if (a.messageId in seguiti || Threader.idNelleReferences(a.references).any { it in seguiti }) a.copy(watched = true)
        else a
    }
}

/** I Message-ID da chiedere al database per [ereditaSeguito]: i propri e quelli nominati. */
fun idPerEreditaSeguito(articoli: List<Article>): List<String> =
    articoli.filterNot { it.watched }
        .flatMap { listOf(it.messageId) + Threader.idNelleReferences(it.references) }
        .filter { it.isNotBlank() }
        .distinct()
