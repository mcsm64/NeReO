/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.1 / 201 (BIG Umberto, Usenet, 10/12/2026) — QUANTO GRIDARE PER UN
 * COLLEGAMENTO IN CHIARO.
 *
 * Fino alla 1.7 sotto ogni server rimasto in chiaro compariva in rosso
 * «Ultimo collegamento NON cifrato — la password viaggia in chiaro». Umberto
 * legge server ANONIMI in sola lettura sulla 119 (blueworldhosting,
 * paganini): li' non c'e' nessuna password, e passa solo cio' che chiunque
 * legge. L'allarme era ridondante, e la frase sulla password era falsa.
 *
 * Regola (piano A di Marco): ROSSO solo se
 *  - il server ha un utente configurato (le credenziali possono partire, o
 *    sono partite perche' l'utente l'ha permesso con l'interruttore);
 *  - su questo server si e' inviato un messaggio in chiaro;
 *  - il server era configurato per cifrare (563 o STARTTLS) e il
 *    collegamento e' finito in chiaro (declassamento).
 * Altrimenti una riga NEUTRA: e' un fatto, non un allarme.
 *
 * ⚠️ Solo VISUALIZZAZIONE. Non decide niente della sicurezza: il rifiuto di
 * mandare la password in chiaro (NntpClient.authenticate, 483),
 * l'interruttore che lo permette, STARTTLS e il controllo del certificato
 * restano dove sono e come sono.
 *
 * Kotlin puro: provata in AvvisoChiaroTest. Chi un giorno mostrasse la
 * cifratura altrove (Diagnostica, scheda del server) chiama QUESTA.
 */
package org.openusenet.reader.data

enum class LivelloChiaro {
    /** Collegamento cifrato, o non ancora osservato: niente da dire. */
    NESSUNO,
    /** In chiaro su un server anonimo, configurato in chiaro, sola lettura. */
    NEUTRO,
    /** In chiaro con un utente configurato: il testo nomina la password. */
    ROSSO_PASSWORD,
    /** In chiaro senza utente, ma con un invio o un declassamento. */
    ROSSO,
}

/**
 * @param cifrata la cifratura OTTENUTA all'ultimo collegamento
 *   ([StatoCifratura.cifrata]); null = non ancora collegato.
 * @param haCredenziali utente configurato. Stesso criterio con cui
 *   `Repository.preparaConnessione` decide se autenticarsi
 *   (`!server.username.isNullOrEmpty()`): vedi [haCredenziali].
 * @param configuratoCifrato `server.ssl || server.startTls`.
 * @param invioInChiaro [StatoCifratura.invioInChiaro] per questo server.
 */
fun livelloAvvisoChiaro(
    cifrata: Boolean?,
    haCredenziali: Boolean,
    configuratoCifrato: Boolean,
    invioInChiaro: Boolean,
): LivelloChiaro = when {
    cifrata != false -> LivelloChiaro.NESSUNO
    haCredenziali -> LivelloChiaro.ROSSO_PASSWORD
    configuratoCifrato || invioInChiaro -> LivelloChiaro.ROSSO
    else -> LivelloChiaro.NEUTRO
}

/**
 * Il criterio «ha credenziali» dell'avviso. ⚠️ E' lo stesso test di
 * `preparaConnessione` (`server.username.isNullOrEmpty()` → nessuna
 * autenticazione), che NON e' stato cambiato per non toccare il percorso di
 * sicurezza nella 1.7.1: se un giorno cambiasse li', va cambiato qui.
 */
fun haCredenziali(username: String?): Boolean = !username.isNullOrEmpty()

/** Comodita' per l'interfaccia: il livello di [server] con lo stato osservato. */
fun livelloAvvisoChiaro(server: Server): LivelloChiaro = livelloAvvisoChiaro(
    cifrata = StatoCifratura.cifrata[server.id],
    haCredenziali = haCredenziali(server.username),
    configuratoCifrato = server.ssl || server.startTls,
    invioInChiaro = StatoCifratura.invioInChiaro[server.id] == true,
)
