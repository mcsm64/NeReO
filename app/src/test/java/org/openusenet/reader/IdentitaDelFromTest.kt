/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.1 / 201 (BIG Umberto) — «e' mio?» guarda indirizzo e nome.
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.data.IdentitaDelFrom

class IdentitaDelFromTest {

    private fun firma(nome: String, email: String) = IdentitaDelFrom.firma(nome, email)!!

    // Il caso della segnalazione: identita' «Cthulhu» = xxxxxx <invalid@invalid.invalid>.
    private val cthulhu = firma("xxxxxx", "invalid@invalid.invalid")

    @Test
    fun stessoIndirizzoNomeDiverso_nonEMio() {
        assertFalse(IdentitaDelFrom.corrisponde("AS <invalid@invalid.invalid>", cthulhu))
    }

    @Test
    fun stessoIndirizzoStessoNome_eMio() {
        assertTrue(IdentitaDelFrom.corrisponde("xxxxxx <invalid@invalid.invalid>", cthulhu))
    }

    @Test
    fun nomeConfrontatoSenzaMaiuscoleVirgoletteESpazi() {
        val f = firma("Mario  Rossi", "mario@example.org")
        assertTrue(IdentitaDelFrom.corrisponde("\"mario rossi\" <MARIO@example.org>", f))
        assertTrue(IdentitaDelFrom.corrisponde("mario@example.org (Mario Rossi)", f))
        assertFalse(IdentitaDelFrom.corrisponde("Mario Bianchi <mario@example.org>", f))
    }

    @Test
    fun nomeConVirgoletteInterne() {
        val f = firma("Mario \"Rossi\"", "mario@example.org")
        assertTrue(IdentitaDelFrom.corrisponde("\"Mario \\\"Rossi\\\"\" <mario@example.org>", f))
    }

    @Test
    fun nomeAccentatoGiaDecodificato() {
        val f = firma("Niccolò", "n@example.org")
        assertTrue(IdentitaDelFrom.corrisponde("Niccolò <n@example.org>", f))
    }

    @Test
    fun identitaSenzaNome_valeIlSoloIndirizzo() {
        val f = firma("", "solo@example.org")
        assertTrue(IdentitaDelFrom.corrisponde("Chiunque <solo@example.org>", f))
        assertTrue(IdentitaDelFrom.corrisponde("solo@example.org", f))
    }

    @Test
    fun identitaConNome_fromSenzaNome_nonEMio() {
        assertFalse(IdentitaDelFrom.corrisponde("invalid@invalid.invalid", cthulhu))
    }

    @Test
    fun identitaSenzaIndirizzo_nessunaFirma() {
        assertNull(IdentitaDelFrom.firma("Generale", "  "))
    }

    @Test
    fun indirizzoNelNome_nonInganna() {
        // L'audit della 1.2.12 resta valido: conta l'indirizzo fra <> in coda.
        val f = firma("", "tuo@indirizzo.it")
        assertFalse(IdentitaDelFrom.corrisponde("\"tuo@indirizzo.it\" <troll@evil.net>", f))
        assertEquals("troll@evil.net", IdentitaDelFrom.indirizzo("\"tuo@indirizzo.it\" <troll@evil.net>"))
    }

    @Test
    fun eMio_bastaUnaFirma() {
        val firme = listOf(cthulhu, firma("BIG Umberto", "user@2130706433.invalid"))
        assertTrue(IdentitaDelFrom.eMio("BIG Umberto <user@2130706433.invalid>", firme))
        assertFalse(IdentitaDelFrom.eMio("AS <invalid@invalid.invalid>", firme))
        assertFalse(IdentitaDelFrom.eMio("BIG Umberto <altro@example.org>", firme))
    }
}
