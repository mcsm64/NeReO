package org.openusenet.reader.nntp

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 1.7.1 / 201 (Bingo3331, con HAL) — CANCEL-LOCK E CANCEL-KEY, RFC 8315.
 *
 * Perche': «Sostituisci» e «Ritira» davano esiti diversi da server a server.
 * Prove di Bingo3331 con la 1.7: OVH toglieva l'originale, Astraweb no,
 * Eternal September e Individual.NET mostravano entrambi. La RFC 5537 §5.4
 * chiede ai server gli stessi controlli del cancel anche per Supersedes, e la
 * RFC 8315 e' il modo standard di dimostrare che chi ritira e' chi ha scritto:
 * l'articolo porta un Cancel-Lock, il ritiro porta la Cancel-Key che lo apre.
 *
 * Alla fonte (RFC 8315, febbraio 2018, letta il 14/12/2026):
 *  - §4: `K = HMAC(sec, uid+mid)`; con un segreto per utente `uid` e' vuoto,
 *    `mid` e' il Message-ID CON le parentesi angolari;
 *  - §2.1/2.2: `c-key = Base64(K)`, `c-lock = Base64(hash(c-key))` — l'hash
 *    si fa sul TESTO Base64 della chiave, non sui byte;
 *  - §6: `sha256` e' obbligatorio, `sha1` non si genera piu';
 *  - §7: segreto di almeno 32 byte casuali crittografici;
 *  - §2: ognuna delle due intestazioni al massimo UNA volta per articolo, ma
 *    con piu' valori: per questo la Cancel-Key porta una chiave per ogni
 *    segreto conosciuto (quello di questo telefono e quelli venuti da un
 *    backup), e il server prova le coppie.
 *
 * Test: i vettori del §5.1 e del §5.2, verificati anche a parte con Python.
 */
object CancelLock {
    private const val SCHEMA = "sha256"
    const val BYTE_SEGRETO = 32

    fun nuovoSegreto(rnd: SecureRandom = SecureRandom()): ByteArray =
        ByteArray(BYTE_SEGRETO).also { rnd.nextBytes(it) }

    /** Base64(K), K = HMAC-SHA256(segreto, uid + messageId). */
    fun chiave(segreto: ByteArray, messageId: String, uid: String = ""): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(segreto, "HmacSHA256"))
        val k = mac.doFinal((uid + messageId.trim()).toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(k)
    }

    /** Base64(SHA-256(testo della chiave in Base64)). */
    fun lucchetto(chiaveBase64: String): String =
        Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(chiaveBase64.toByteArray(Charsets.US_ASCII))
        )

    /** La riga `Cancel-Lock:` per un articolo che esce con [messageId]. */
    fun rigaLock(segreto: ByteArray, messageId: String): String =
        "Cancel-Lock: $SCHEMA:" + lucchetto(chiave(segreto, messageId))

    /**
     * Le righe `Cancel-Key:` per ritirare o sostituire [messageId]: una chiave
     * per ogni segreto, ripiegate una per riga (RFC 5322 §2.2.3: la
     * continuazione comincia con uno spazio). Vuota se non c'e' alcun segreto.
     */
    fun righeKey(segreti: List<ByteArray>, messageId: String): List<String> {
        val chiavi = segreti.map { "$SCHEMA:" + chiave(it, messageId) }.distinct()
        if (chiavi.isEmpty()) return emptyList()
        return listOf("Cancel-Key: " + chiavi.first()) + chiavi.drop(1).map { " $it" }
    }

    fun codifica(segreto: ByteArray): String = Base64.getEncoder().encodeToString(segreto)

    /** null se non e' Base64 valido o non ha la lunghezza giusta (dati da un backup). */
    fun decodifica(testo: String): ByteArray? =
        runCatching { Base64.getDecoder().decode(testo.trim()) }.getOrNull()
            ?.takeIf { it.size == BYTE_SEGRETO }
}
