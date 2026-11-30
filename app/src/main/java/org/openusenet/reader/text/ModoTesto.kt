/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.6.6 / 196 (vort3 su Usenet, 23/11; piano A di Marco) — A CAPO E GRANDEZZA
 * DEL TESTO DALLA BARRA DI LETTURA.
 *
 * La richiesta: «a button to quickly toggle between wrap modes without going
 * into settings», e «+/=/- buttons ... to increase/reset/decrease font size».
 * Per i messaggi normali vuole i capoversi interi (il riflusso che c'e' gia');
 * per l'ASCII art e le tabelle nessun a capo, con lo scorrimento orizzontale.
 *
 * PERCHE' UN FILE A PARTE. Le azioni di barra sono due fasci: quello del
 * telefono (`ArticleScreen`) e quello dei pannelli (`AzioniLettura`). Le
 * quattro azioni nuove agiscono su preferenze GLOBALI, come «muta citazioni»:
 * la regola sta qui una volta, e i due fasci la chiamano. Le funzioni pure
 * (senza AppSettings) sono quelle provate in `ModoTestoTest`.
 */
package org.openusenet.reader.text

import org.openusenet.reader.AppSettings
import kotlin.math.abs

/**
 * I tre modi di andare a capo nel corpo del messaggio.
 *
 * Non si salva come nome di enum: dietro ci sono due booleani, `reflowText`
 * (che esiste dalla 1.2 e resta in Aspetto) e `senzaACapo`. Cosi' chi aveva
 * il riflusso acceso lo ritrova acceso, e nessun nome di enum finisce nelle
 * preferenze.
 */
enum class ModoACapo { RIFLUSSO, ORIGINALE, NESSUNO }

/** Il modo che corrisponde alle due preferenze. «Nessun a capo» vince. */
fun modoACapo(riflusso: Boolean, senzaACapo: Boolean): ModoACapo = when {
    senzaACapo -> ModoACapo.NESSUNO
    riflusso -> ModoACapo.RIFLUSSO
    else -> ModoACapo.ORIGINALE
}

/**
 * Il giro del pulsante: riflusso → nessun a capo → righe originali → riflusso.
 *
 * L'ordine non e' casuale. Dal riflusso, che e' il modo di vort3 per i
 * messaggi normali, UN tocco porta al modo per l'ASCII art; dalle righe
 * originali, il predefinito di chi non ha mai toccato niente, un tocco porta
 * al riflusso.
 */
fun prossimoModoACapo(modo: ModoACapo): ModoACapo = when (modo) {
    ModoACapo.RIFLUSSO -> ModoACapo.NESSUNO
    ModoACapo.NESSUNO -> ModoACapo.ORIGINALE
    ModoACapo.ORIGINALE -> ModoACapo.RIFLUSSO
}

/**
 * Le grandezze del testo del messaggio, in rapporto a quella di Aspetto.
 *
 * E' una scala SOLO del corpo: `bodyFontScale` ingrandisce tutta
 * l'interfaccia (vedi Theme.kt), e un «+» che facesse crescere anche menu e
 * barre non e' quello che si chiede leggendo.
 */
val SCALE_CORPO: List<Float> = listOf(0.6f, 0.7f, 0.8f, 0.9f, 1.0f, 1.15f, 1.3f, 1.5f, 1.75f, 2.0f)

/** Il gradino piu' vicino a [s]: un valore salvato fuori elenco non blocca i pulsanti. */
private fun gradino(s: Float): Int = SCALE_CORPO.indices.minBy { abs(SCALE_CORPO[it] - s) }

fun scalaPiu(s: Float): Float = SCALE_CORPO[(gradino(s) + 1).coerceAtMost(SCALE_CORPO.lastIndex)]
fun scalaMeno(s: Float): Float = SCALE_CORPO[(gradino(s) - 1).coerceAtLeast(0)]
fun puoIngrandire(s: Float): Boolean = gradino(s) < SCALE_CORPO.lastIndex
fun puoRimpicciolire(s: Float): Boolean = gradino(s) > 0

/**
 * Le quattro azioni, eseguite sulle preferenze. Restituisce false se [id] non
 * e' una di queste, cosi' chi chiama prosegue con le sue.
 */
fun eseguiModoTesto(id: String): Boolean {
    when (id) {
        "a_capo" -> {
            val nuovo = prossimoModoACapo(modoACapo(AppSettings.reflowText, AppSettings.senzaACapo))
            AppSettings.reflowText = nuovo == ModoACapo.RIFLUSSO
            AppSettings.senzaACapo = nuovo == ModoACapo.NESSUNO
        }
        "testo_piu" -> AppSettings.scalaCorpo = scalaPiu(AppSettings.scalaCorpo)
        "testo_meno" -> AppSettings.scalaCorpo = scalaMeno(AppSettings.scalaCorpo)
        "testo_normale" -> AppSettings.scalaCorpo = 1.0f
        else -> return false
    }
    AppSettings.save()
    return true
}

/** Se l'azione si puo' fare adesso: «+» e «−» si spengono ai due capi della scala. */
fun modoTestoDisponibile(id: String): Boolean = when (id) {
    "testo_piu" -> puoIngrandire(AppSettings.scalaCorpo)
    "testo_meno" -> puoRimpicciolire(AppSettings.scalaCorpo)
    "testo_normale" -> AppSettings.scalaCorpo != 1.0f
    else -> true
}

/** Il pulsante «a capo» si colora quando non si va a capo: dice che si scorre di lato. */
fun modoTestoEvidenziato(id: String): Boolean = id == "a_capo" && AppSettings.senzaACapo
