/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.6.7 / 198 (Bingo3331 e HAL, it.test su Astraweb) — IL MESSAGE-ID LO SCRIVE
 * NEREO, PRIMA DEL POST.
 *
 * Astraweb, dopo il 240, numera l'articolo minuti dopo: GROUP resta fermo e il
 * sync non lo trova. Per Message-ID invece lo serve subito (STAT 223, HEAD 221):
 * prova a mano di Bingo3331 del 7/12, col Message-ID scritto dal client e
 * conservato identico. Ma per chiedere un articolo per Message-ID bisogna
 * saperlo, e il 240 di Astraweb non lo dice («240 Article Posted»).
 *
 * Alla fonte:
 *  - RFC 5537 §3.4.1: nel proto-articolo il Message-ID MAY mancare, quindi il
 *    lettore puo' anche scriverlo; §3.5 passo 6: l'injecting agent «MUST NOT
 *    alter or delete any existing Message-ID header field»;
 *  - RFC 5536 §3.1.3: `<id-left@id-right>`, al massimo 250 ottetti con le
 *    parentesi; «SHOULD use a domain name as the <id-right>»;
 *  - RFC 3977 App. A.3: il POST «SHOULD contain» un Message-ID, e nei reinvii
 *    deve essere lo stesso, cosi' il server riconosce il doppione.
 *
 * FORMA: `<UUID@dominio-del-From>`. Il dominio e' gia' pubblico nel From; lo
 * UUID (122 bit casuali, SecureRandom) e' la forma che usa gia' Thunderbird:
 * nessuna impronta di NeReO quando lo User-Agent e' spento. Mai «nereo» qui.
 * Senza un dominio valido nel From: nessun Message-ID, lo scrive il server
 * come sempre.
 */
package org.openusenet.reader.nntp

import java.io.IOException
import java.util.UUID

/** Un'etichetta di dominio: lettere, cifre, trattino. Niente di esotico. */
private val ETICHETTA = Regex("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?")

/** RFC 5536 §3.1.3, parentesi comprese. */
const val MESSAGE_ID_MAX = 250

/** Il dominio di [email] adatto a fare da id-right, minuscolo; null se non va. */
fun dominioPerMessageId(email: String): String? {
    val e = email.trim()
    val i = e.lastIndexOf('@')
    if (i <= 0 || i == e.length - 1) return null
    val dominio = e.substring(i + 1).lowercase()
    val etichette = dominio.split('.')
    if (etichette.any { !ETICHETTA.matches(it) }) return null
    return dominio
}

/** Un Message-ID nuovo per un articolo spedito da [email], o null (lo scrivera' il server). */
fun nuovoMessageId(email: String, uuid: () -> UUID = UUID::randomUUID): String? {
    val dominio = dominioPerMessageId(email) ?: return null
    return "<${uuid()}@$dominio>".takeIf { it.length <= MESSAGE_ID_MAX }
}

/**
 * Spedisce [intestazioni] + riga vuota + [corpo]; con [messageId] la riga
 * `Message-ID:` va in testa. Ritorna il Message-ID con cui l'articolo e' sul
 * server, o null se non si sa (l'ha scritto il server).
 *
 * QUANDO IL POST NON RIESCE, con un Message-ID nostro si chiede prima al server
 * se l'articolo c'e' gia': reinviare alla cieca puo' DUPLICARE il post, se il
 * primo invio era arrivato.
 *  - 441 (o altro rifiuto dopo l'articolo) e STAT 223: c'e', e' un successo;
 *  - 441 e STAT 430: forse il server non gradisce il nostro Message-ID; si
 *    rimanda SENZA, il meccanismo di prima della 1.6.7;
 *  - nessuna risposta dopo il punto finale: la connessione e' persa, si chiede
 *    con [statAltrove] (una connessione nuova). 223 = successo; altrimenti
 *    resta l'errore, come prima: la bozza e' salva e l'utente decide;
 *  - ogni altro caso: l'errore originale.
 */
suspend fun inviaConMessageId(
    client: NntpClient,
    intestazioni: List<String>,
    corpo: List<String>,
    messageId: String?,
    statAltrove: suspend (String) -> Boolean?,
): String? {
    if (messageId == null) {
        NntpLog.diag("invio: Message-ID lasciato al server (nessun dominio valido nel From)")
        client.post(intestazioni + "" + corpo)
        return null
    }
    NntpLog.diag("invio: Message-ID scritto dal lettore $messageId")
    try {
        client.post(listOf("Message-ID: $messageId") + intestazioni + "" + corpo)
        return messageId
    } catch (e: NntpException) {
        val presente = runCatching { client.statPerMessageId(messageId) }.getOrNull()
        NntpLog.diag("invio rifiutato (${e.code}); STAT $messageId: ${descrivi(presente)}")
        if (presente == true) return messageId
        if (presente == false && e.code == 441) {
            NntpLog.diag("invio: si riprova senza Message-ID, lo scrivera' il server")
            client.post(intestazioni + "" + corpo)
            return null
        }
        throw e
    } catch (e: IOException) {
        val presente = runCatching { statAltrove(messageId) }.getOrNull()
        NntpLog.diag("invio senza risposta; STAT $messageId su una connessione nuova: ${descrivi(presente)}")
        if (presente == true) return messageId
        throw e
    }
}

private fun descrivi(presente: Boolean?) = when (presente) {
    true -> "c'e' (223)"
    false -> "non c'e' (430)"
    null -> "non si sa"
}
