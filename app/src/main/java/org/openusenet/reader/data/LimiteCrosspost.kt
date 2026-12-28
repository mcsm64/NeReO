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
 * 1.7.6 / 208 (utenti italiani, piano C di Marco) — DI SERIE SI TORNA A 3.
 * Il 6 si attiva nelle impostazioni ([org.openusenet.reader.AppSettings.crosspostEsteso])
 * e non vale mai se anche UNO SOLO dei gruppi e' di una gerarchia italiana.
 *
 * PERCHE' 3 NEI GRUPPI ITALIANI. Il metamanifesto di it.* (GCN,
 * http://www.news.nic.it/doc/metamanifesto.html, riletto il 28/12/2026) mette fra
 * gli articoli «inaccettabili» quelli «in crosspost con piu' di 3 newsgroup senza
 * adeguato followup-to». NeReO e' piu' stretto della regola in due punti, per
 * scelta di Marco: il 3 vale anche col Followup-To, e vale anche in it-alt.*,
 * italia.* e free.it.*, che non dipendono da quel regolamento.
 *
 * Kotlin puro, provato in LimiteCrosspostTest. I numeri stanno SOLO qui: li
 * leggono i selettori, le due schermate di scrittura e postArticle. Prima erano
 * due, e quello dell'invio tagliava in silenzio i gruppi di troppo.
 */
package org.openusenet.reader.data

/** Il massimo di serie, e quello che resta sempre nelle gerarchie italiane. */
const val CROSSPOST_MAX_DI_SERIE = 3

/** Il massimo per chi lo attiva nelle impostazioni, fuori dalle gerarchie italiane. */
const val CROSSPOST_MAX_ESTESO = 6

/** Le gerarchie italiane, col punto finale: `italy.x` o `item.x` non c'entrano. */
private val GERARCHIE_ITALIANE = listOf("it.", "it-alt.", "italia.", "free.it.")

/** Le stesse gerarchie come si leggono sullo schermo. */
val GERARCHIE_ITALIANE_TESTO: String = GERARCHIE_ITALIANE.joinToString(", ") { "$it*" }

fun eGruppoItaliano(gruppo: String): Boolean =
    GERARCHIE_ITALIANE.any { gruppo.trim().startsWith(it, ignoreCase = true) }

/** Il massimo di gruppi per un messaggio che esce in [gruppi]. Ne basta uno italiano. */
fun massimoCrosspost(gruppi: Collection<String>, esteso: Boolean): Int =
    if (esteso && gruppi.none(::eGruppoItaliano)) CROSSPOST_MAX_ESTESO else CROSSPOST_MAX_DI_SERIE

/**
 * C'e' ancora posto per [nuovo] accanto a [scelti]? Il massimo si calcola CON lui
 * dentro: con quattro gruppi esteri gia' scelti, un gruppo di it.* non entra.
 */
fun postoNelCrosspost(nuovo: String, scelti: Collection<String>, esteso: Boolean): Boolean =
    scelti.size < massimoCrosspost(scelti + nuovo, esteso)

/** Fin qui il Followup-To e' facoltativo; e' anche il tetto dei gruppi preselezionati. */
const val CROSSPOST_SENZA_FOLLOWUP = 3

enum class ProblemaCrosspost { TROPPI_GRUPPI, SERVE_FOLLOWUP }

/** Perche' il messaggio non puo' partire verso [gruppi], o null se puo'. `poster` vale. */
fun problemaCrosspost(
    gruppi: List<String>,
    scelta: SceltaFollowup,
    esteso: Boolean,
): ProblemaCrosspost? {
    val quanti = gruppi.map { it.trim() }.filter { it.isNotEmpty() }.distinct().size
    return when {
        quanti > massimoCrosspost(gruppi, esteso) -> ProblemaCrosspost.TROPPI_GRUPPI
        quanti > CROSSPOST_SENZA_FOLLOWUP && followupInUscita(scelta, gruppi) == null ->
            ProblemaCrosspost.SERVE_FOLLOWUP
        else -> null
    }
}
