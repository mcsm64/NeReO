/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Astrazione per cifrare/decifrare le password server. Il core (Repository)
 * dipende solo da questa interfaccia, così resta testabile su JVM con il
 * NoOp; su Android viene iniettato KeystoreCipher.
 */
package org.openusenet.reader.security

/**
 * 1.7.5 / 207 (SiMcarD) — l'esito della LETTURA di una password salvata.
 *
 * Prima la lettura restituiva una stringa, e una password illeggibile usciva
 * "" come una password che non c'e': la causa andava persa. Le tre cose sono
 * diverse e chi legge deve poterle distinguere.
 *
 * Classi normali e non `data`: un toString generato scriverebbe la password.
 */
sealed interface EsitoPassword {
    object Assente : EsitoPassword
    class Leggibile(val valore: String) : EsitoPassword
    class Illeggibile(val causa: Exception) : EsitoPassword
}

interface PasswordCipher {
    /** Cifra il testo in chiaro. DEVE essere idempotente: cifrare un valore già cifrato lo lascia invariato. */
    fun encrypt(plain: String): String
    /** Legge un valore salvato; un valore legacy in chiaro (senza marcatore) è leggibile com'è. Non lancia. */
    fun leggi(stored: String): EsitoPassword

    /** Passthrough per i test JVM (nessun Keystore disponibile fuori da Android). */
    object NoOp : PasswordCipher {
        override fun encrypt(plain: String): String = plain
        override fun leggi(stored: String): EsitoPassword =
            if (stored.isEmpty()) EsitoPassword.Assente else EsitoPassword.Leggibile(stored)
    }
}
