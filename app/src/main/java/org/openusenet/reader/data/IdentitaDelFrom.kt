/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader.data

/**
 * 1.7.1 / 201 — «E' MIO?» GUARDA ANCHE IL NOME, NON SOLO L'INDIRIZZO.
 *
 * LA SEGNALAZIONE (BIG Umberto, 13 dicembre 2026): in it.comp.reti.locali,
 * discussione «Switch Ethernet 8 porte», NeReO lo segnava come partecipante
 * (l'omino, e 6 «risposte a me») in tutte le discussioni dove scriveva AS.
 * La sua identita' «Cthulhu» ha l'indirizzo `invalid@invalid.invalid`; AS
 * scrive come `AS <invalid@invalid.invalid>`. Fino alla 1.7 il criterio
 * guardava SOLO l'indirizzo: per NeReO i messaggi di AS erano suoi.
 *
 * `invalid@invalid.invalid`, `nospam@...` e simili sono segnaposto usati da
 * molti: l'indirizzo, da solo, non identifica nessuno. Gli effetti non erano
 * solo estetici: Sostituisci e Ritira comparivano sui messaggi di AS, e
 * ignorando una discussione i suoi messaggi venivano protetti come propri.
 *
 * IL CRITERIO, ORA: un From e' mio se esiste un'identita' con lo stesso
 * indirizzo E lo stesso nome. Se l'identita' non ha un nome, vale il solo
 * indirizzo (il comportamento di prima: e' l'unico dato che abbiamo).
 *
 * Il nome si confronta normalizzato ([normalizzaNome]): senza virgolette,
 * senza barre di escape, con gli spazi ridotti a uno, senza distinguere
 * maiuscole e minuscole. Il From in archivio e' gia' decodificato dal MIME
 * (NntpClient lo passa per `MimeUtil.decodeWords`), quindi un nome accentato
 * si confronta col nome dell'identita' scritto in chiaro.
 *
 * LIMITE DICHIARATO: chi ha cambiato il nome dell'identita' nel tempo non
 * vede piu' come «suoi» i messaggi scritti col nome vecchio. E' il prezzo di
 * non scambiare per propri i messaggi altrui; la scelta e' di Marco (piano A).
 *
 * Kotlin puro: si prova in IdentitaDelFromTest.
 */

/** Un'identita' ridotta ai due dati che servono a riconoscere i miei post. */
data class FirmaMia(
    /** Minuscolo, non vuoto. */
    val indirizzo: String,
    /** Normalizzato con [IdentitaDelFrom.normalizzaNome]; vuoto = nessun nome. */
    val nome: String,
)

object IdentitaDelFrom {

    /**
     * Estrae l'indirizzo vero da un campo From, minuscolo. null se non se ne
     * riconosce uno. (Era `AppSettings.indirizzoDelFrom`, 1.2.12: spostato
     * qui senza cambiarlo, perche' sia provabile.)
     *
     *   Nome Cognome <tizio@example.org>      → si prende ciò che sta fra <>
     *   tizio@example.org (Nome Cognome)      → si prende ciò che precede la (
     * Nel primo caso si usa l'ULTIMA coppia di parentesi angolari: un nome
     * visualizzato può contenerne una finta, quella vera è sempre in coda.
     */
    fun indirizzo(fromField: String): String? {
        val f = fromField.trim()
        val apre = f.lastIndexOf('<')
        val chiude = f.lastIndexOf('>')
        val grezzo = if (apre >= 0 && chiude > apre) {
            f.substring(apre + 1, chiude)
        } else {
            f.substringBefore('(').trim()
        }
        val addr = grezzo.trim().lowercase()
        return addr.takeIf { it.contains('@') && !it.any { c -> c.isWhitespace() } }
    }

    /**
     * Il nome visualizzato del From, normalizzato; vuoto se non c'e'. Stesse
     * due forme di [indirizzo]. Non si usa `nickEIndirizzo` dei filtri: toglie
     * TUTTE le virgolette in testa e in coda, e un nome come
     * `"Mario \"Rossi\""` ne uscirebbe con una barra rimasta in fondo.
     */
    fun nome(fromField: String): String {
        val f = fromField.trim()
        val apre = f.lastIndexOf('<')
        val chiude = f.lastIndexOf('>')
        val grezzo = if (apre >= 0 && chiude > apre) {
            f.substring(0, apre)
        } else {
            val pa = f.indexOf('(')
            val pc = f.lastIndexOf(')')
            if (pa >= 0 && pc > pa) f.substring(pa + 1, pc) else ""
        }
        return normalizzaNome(grezzo)
    }

    /**
     * Virgolette esterne e barre di escape via, spazi ridotti a uno,
     * minuscole. `"Mario \"Rossi\""` e `mario  "rossi"` danno lo stesso nome.
     */
    fun normalizzaNome(s: String): String {
        var t = s.trim()
        if (t.length >= 2 && t.first() == '"' && t.last() == '"') t = t.substring(1, t.length - 1)
        t = t.replace("\\\"", "\"").replace("\\\\", "\\")
        return t.trim().replace(Regex("\\s+"), " ").lowercase()
    }

    /** La firma di un'identita'; null se l'identita' non ha un indirizzo. */
    fun firma(nome: String, email: String): FirmaMia? {
        val indirizzo = email.trim().lowercase().takeIf { it.isNotBlank() } ?: return null
        return FirmaMia(indirizzo, normalizzaNome(nome))
    }

    /** true se [fromField] e' stato scritto con l'identita' [firma]. */
    fun corrisponde(fromField: String, firma: FirmaMia): Boolean {
        val addr = indirizzo(fromField) ?: return false
        if (addr != firma.indirizzo) return false
        return firma.nome.isEmpty() || nome(fromField) == firma.nome
    }

    /** true se [fromField] corrisponde ad almeno una delle [firme]. */
    fun eMio(fromField: String, firme: Collection<FirmaMia>): Boolean =
        firme.any { corrisponde(fromField, it) }
}
