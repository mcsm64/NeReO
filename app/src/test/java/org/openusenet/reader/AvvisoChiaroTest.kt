/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.1 / 201 (BIG Umberto) — il livello dell'avviso «collegamento in chiaro».
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.data.LivelloChiaro
import org.openusenet.reader.data.haCredenziali
import org.openusenet.reader.data.livelloAvvisoChiaro

class AvvisoChiaroTest {

    private fun livello(
        cifrata: Boolean?,
        credenziali: Boolean = false,
        configuratoCifrato: Boolean = false,
        invio: Boolean = false,
    ) = livelloAvvisoChiaro(cifrata, credenziali, configuratoCifrato, invio)

    @Test
    fun `il caso di Umberto - anonimo, configurato in chiaro, sola lettura - neutro`() {
        assertEquals(LivelloChiaro.NEUTRO, livello(cifrata = false))
    }

    @Test
    fun `credenziali in chiaro - rosso con la password`() {
        // Interruttore acceso o spento: la funzione non lo guarda, resta rosso.
        assertEquals(LivelloChiaro.ROSSO_PASSWORD, livello(cifrata = false, credenziali = true))
    }

    @Test
    fun `credenziali e STARTTLS declassato - rosso con la password`() {
        assertEquals(
            LivelloChiaro.ROSSO_PASSWORD,
            livello(cifrata = false, credenziali = true, configuratoCifrato = true),
        )
    }

    @Test
    fun `anonimo ma configurato cifrato e finito in chiaro - rosso`() {
        assertEquals(LivelloChiaro.ROSSO, livello(cifrata = false, configuratoCifrato = true))
    }

    @Test
    fun `anonimo in chiaro con un invio - rosso`() {
        assertEquals(LivelloChiaro.ROSSO, livello(cifrata = false, invio = true))
    }

    @Test
    fun `tutto cifrato - nessun avviso, qualunque cosa ci sia intorno`() {
        for (cred in listOf(false, true)) for (conf in listOf(false, true)) for (inv in listOf(false, true)) {
            assertEquals(LivelloChiaro.NESSUNO, livello(true, cred, conf, inv))
        }
    }

    @Test
    fun `mai collegato - nessun avviso`() {
        assertEquals(LivelloChiaro.NESSUNO, livello(cifrata = null, credenziali = true, invio = true))
    }

    @Test
    fun `credenziali - stesso criterio di preparaConnessione`() {
        assertFalse(haCredenziali(null))
        assertFalse(haCredenziali(""))
        assertTrue(haCredenziali("umberto"))
        // Uno spazio e' un utente (preparaConnessione usa isNullOrEmpty, non isBlank).
        assertTrue(haCredenziali(" "))
    }
}
