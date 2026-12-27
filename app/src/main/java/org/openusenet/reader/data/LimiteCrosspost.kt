/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.5 / 207 (chiesto da piu' utenti, piano A di Marco) — CROSSPOST FINO A 6
 * GRUPPI, CON IL FOLLOWUP-TO OBBLIGATORIO DAL QUARTO.
 *
 * Fonti: metamanifesto di it.* (oltre 3 gruppi serve un followup-to adeguato);
 * RFC 1855 (cinque-sei gruppi al massimo); cleanfeed di serie, che in alcune
 * gerarchie rifiuta oltre 6.
 *
 * Kotlin puro, provato in LimiteCrosspostTest. I due numeri stanno SOLO qui: li
 * leggono i selettori, le due schermate di scrittura e postArticle. Prima erano
 * due, e quello dell'invio tagliava in silenzio i gruppi di troppo.
 */
package org.openusenet.reader.data

/** Numero massimo di gruppi su cui un messaggio puo' uscire (deciso da Marco). */
const val CROSSPOST_MAX_GROUPS = 6

/** Fin qui il Followup-To e' facoltativo; e' anche il tetto dei gruppi preselezionati. */
const val CROSSPOST_SENZA_FOLLOWUP = 3

enum class ProblemaCrosspost { TROPPI_GRUPPI, SERVE_FOLLOWUP }

/** Perche' il messaggio non puo' partire verso [gruppi], o null se puo'. `poster` vale. */
fun problemaCrosspost(gruppi: List<String>, scelta: SceltaFollowup): ProblemaCrosspost? {
    val quanti = gruppi.map { it.trim() }.filter { it.isNotEmpty() }.distinct().size
    return when {
        quanti > CROSSPOST_MAX_GROUPS -> ProblemaCrosspost.TROPPI_GRUPPI
        quanti > CROSSPOST_SENZA_FOLLOWUP && followupInUscita(scelta, gruppi) == null ->
            ProblemaCrosspost.SERVE_FOLLOWUP
        else -> null
    }
}
