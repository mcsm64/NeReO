/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Cifratura delle password server (AES-256/GCM), senza dipendenze Android:
 * da dove viene la chiave lo sa il [DepositoChiave]. Il blob cifrato e'
 * prefissato dal marcatore "enc:1:"; formato invariato dalla v0.8.
 *
 * 1.7.5 / 207 (SiMcarD: password persa a ogni riavvio) — LEGGERE NON CREA MAI
 * UNA CHIAVE. Prima lettura e scrittura passavano dalla stessa funzione: se in
 * lettura il Keystore non restituiva la chiave, anche solo per un momento, se
 * ne generava una nuova con lo stesso alias, che SOSTITUIVA quella buona.
 * Tutte le password salvate diventavano illeggibili per sempre.
 *
 * Migrazione trasparente: un valore senza marcatore è considerato legacy in
 * chiaro, viene usato così com'è e verrà ricifrato al primo salvataggio.
 */
package org.openusenet.reader.security

import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface DepositoChiave {
    /** La chiave esistente, o null se non c'e'. Non ne crea mai una. */
    fun esistente(): SecretKey?
    /** Crea la chiave (sostituendo quella con lo stesso alias, se c'e'). */
    fun crea(): SecretKey
    /** true se [e] dice che la chiave c'e' ma e' perduta per sempre. */
    fun perduta(e: Exception): Boolean
}

/** Il deposito non ha la chiave con cui la password era stata cifrata. */
class ChiaveAssenteException : GeneralSecurityException("password key not found in the keystore")

open class CifrarioPassword(private val deposito: DepositoChiave) : PasswordCipher {

    private val marker = "enc:1:"

    /**
     * Solo per CIFRARE. Sincronizzata: due salvataggi insieme senza chiave ne
     * creerebbero due, e la seconda renderebbe illeggibile cio' che ha cifrato
     * la prima. Se il Keystore da' un errore diverso da «chiave perduta»,
     * risale: sostituire la chiave butterebbe via le altre password.
     */
    @Synchronized
    private fun chiavePerCifrare(): SecretKey {
        val esistente = try {
            chiaveEsistente()
        } catch (e: Exception) {
            if (!deposito.perduta(e)) throw e
            null
        }
        return esistente ?: deposito.crea()
    }

    /** Due tentativi: il Keystore puo' mancare la prima risposta. */
    private fun chiaveEsistente(): SecretKey? =
        try {
            deposito.esistente()
        } catch (_: Exception) {
            null
        } ?: deposito.esistente()

    override fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        if (plain.startsWith(marker)) return plain // idempotente: già cifrato
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, chiavePerCifrare())
        val iv = c.iv
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        val blob = ByteArray(1 + iv.size + ct.size)
        blob[0] = iv.size.toByte()
        System.arraycopy(iv, 0, blob, 1, iv.size)
        System.arraycopy(ct, 0, blob, 1 + iv.size, ct.size)
        return marker + Base64.getEncoder().encodeToString(blob)
    }

    override fun leggi(stored: String): EsitoPassword {
        if (stored.isEmpty()) return EsitoPassword.Assente
        if (!stored.startsWith(marker)) return EsitoPassword.Leggibile(stored) // legacy in chiaro
        return try {
            val blob = Base64.getDecoder().decode(stored.removePrefix(marker))
            val ivLen = blob[0].toInt()
            val iv = blob.copyOfRange(1, 1 + ivLen)
            val ct = blob.copyOfRange(1 + ivLen, blob.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, chiaveEsistente() ?: throw ChiaveAssenteException(), GCMParameterSpec(128, iv))
            EsitoPassword.Leggibile(String(c.doFinal(ct), Charsets.UTF_8))
        } catch (e: Exception) {
            EsitoPassword.Illeggibile(e) // mai un crash, ma la causa si conserva
        }
    }
}
