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
 * 1.7.1 / 201 (BIG Umberto, 9/12, voce B di Marco) — IL MESSAGE-ID PROPOSTO
 * DAL SERVER NEL 340.
 *
 * Alcuni server INN rispondono al POST «340 Ok, recommended message-ID <…>»
 * (riportato da Umberto; la riga esatta nel sorgente di INN NON e' stata
 * trovata il 10/12: post.c, nnrpd.c, article.c, misc.c, line.c letti, cmd.c
 * assente). Se il server lo propone, NeReO usa quello: e' il server che lo
 * garantisce unico. Lo genera da se' ([nuovoMessageId]) solo se manca
 * (Astraweb: «340 Send article»).
 *
 * Alla fonte: RFC 3977 §6.3.1 non definisce un Message-ID nel 340 (il testo
 * della risposta e' libero) e non obbliga il client; RFC 5537 §3.4.1 lascia il
 * Message-ID al posting agent (MAY ometterlo). Quindi usarlo e' lecito, non
 * dovuto.
 *
 * Per non dipendere dalla frase: si prende il PRIMO `<id-left@id-right>` del
 * testo, con i caratteri stampabili ASCII senza spazi ne' parentesi angolari, e
 * al massimo [MESSAGE_ID_MAX] ottetti. «end with <CR-LF>.<CR-LF>» (l'esempio
 * della RFC 3977) non ha la chiocciola e non viene preso. Un valore cosi'
 * stretto non puo' portare un a-capo nell'intestazione.
 */
private const val CARATTERE_ID = "[\\x21-\\x3B\\x3D\\x3F\\x41-\\x7E]"   // stampabili, senza < > @
private val PROPOSTO = Regex("<$CARATTERE_ID+@$CARATTERE_ID+>")

fun messageIdProposto(testo340: String): String? =
    PROPOSTO.find(testo340)?.value?.takeIf { it.length <= MESSAGE_ID_MAX }

/**
 * Spedisce [intestazioni] + riga vuota + [corpo]; la riga `Message-ID:` va in
 * testa con quello proposto dal server nel 340, se c'e', altrimenti con
 * [messageId]. Ritorna il Message-ID con cui l'articolo e' sul server, o null
 * se non si sa (l'ha scritto il server).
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
    // 1.7.1 / 201 (Bingo3331): intestazioni che dipendono dal Message-ID DAVVERO
    // usato (il Cancel-Lock, RFC 8315). Si chiamano solo quando l'articolo parte
    // con un Message-ID: nel reinvio senza, lo scrive il server, e un lucchetto
    // legato a un altro id renderebbe il post impossibile da ritirare.
    intestazioniPerId: (String) -> List<String> = { emptyList() },
    statAltrove: suspend (String) -> Boolean?,
): String? {
    // Il Message-ID davvero usato: si sa solo dopo il 340. null = 340 non
    // arrivato, oppure articolo spedito senza (lo scrive il server).
    var usato: String? = null
    try {
        client.post { testo340 ->
            val proposto = messageIdProposto(testo340)
            usato = proposto ?: messageId
            when {
                proposto != null -> NntpLog.diag("invio: Message-ID proposto dal server $proposto")
                messageId != null -> NntpLog.diag("invio: Message-ID scritto dal lettore $messageId")
                else -> NntpLog.diag("invio: Message-ID lasciato al server (nessun dominio valido nel From)")
            }
            usato?.let { listOf("Message-ID: $it") + intestazioniPerId(it) + intestazioni + "" + corpo }
                ?: (intestazioni + "" + corpo)
        }
        return usato
    } catch (e: NntpException) {
        // Rifiuto prima del 340 (440) o articolo senza Message-ID: niente da
        // chiedere al server, l'errore resta com'e' (comportamento di prima).
        val id = usato ?: throw e
        val presente = runCatching { client.statPerMessageId(id) }.getOrNull()
        NntpLog.diag("invio rifiutato (${e.code}); STAT $id: ${descrivi(presente)}")
        if (presente == true) return id
        if (presente == false && e.code == 441) {
            NntpLog.diag("invio: si riprova senza Message-ID, lo scrivera' il server")
            client.post(intestazioni + "" + corpo)
            return null
        }
        throw e
    } catch (e: IOException) {
        val id = usato ?: throw e
        val presente = runCatching { statAltrove(id) }.getOrNull()
        NntpLog.diag("invio senza risposta; STAT $id su una connessione nuova: ${descrivi(presente)}")
        if (presente == true) return id
        throw e
    }
}

private fun descrivi(presente: Boolean?) = when (presente) {
    true -> "c'e' (223)"
    false -> "non c'e' (430)"
    null -> "non si sa"
}
