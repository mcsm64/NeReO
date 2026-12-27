/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.5 / 207 (SiMcarD): password salvata, illeggibile, assente.
 */
package org.openusenet.reader

import java.security.UnrecoverableKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.data.RigaPassword
import org.openusenet.reader.data.StatoPassword
import org.openusenet.reader.data.passwordDaSalvare
import org.openusenet.reader.data.rigaPassword
import org.openusenet.reader.security.ChiaveAssenteException
import org.openusenet.reader.security.CifrarioPassword
import org.openusenet.reader.security.DepositoChiave
import org.openusenet.reader.security.EsitoPassword

class StatoPasswordTest {

    private class DepositoFinto : DepositoChiave {
        var chiave: SecretKey? = null
        var create = 0
        /** Gli errori delle prossime letture, uno per lettura. */
        val errori = ArrayDeque<Exception>()
        /** Quante delle prossime letture rispondono «non c'e'». */
        var vuote = 0

        override fun esistente(): SecretKey? {
            errori.removeFirstOrNull()?.let { throw it }
            if (vuote > 0) { vuote--; return null }
            return chiave
        }

        override fun crea(): SecretKey {
            create++
            return KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { chiave = it }
        }

        override fun perduta(e: Exception) = e is UnrecoverableKeyException
    }

    private fun valore(e: EsitoPassword) = (e as EsitoPassword.Leggibile).valore

    @Test
    fun `andata e ritorno, anche con un cifrario nuovo sulla stessa chiave`() {
        val d = DepositoFinto()
        val blob = CifrarioPassword(d).encrypt(" pàss word ")
        assertTrue(blob.startsWith("enc:1:"))
        assertEquals(" pàss word ", valore(CifrarioPassword(d).leggi(blob)))
        assertEquals(blob, CifrarioPassword(d).encrypt(blob))
        assertEquals(1, d.create)
    }

    @Test
    fun `leggere senza chiave non ne crea una, e quando torna la password si legge`() {
        val d = DepositoFinto()
        val c = CifrarioPassword(d)
        val blob = c.encrypt("segreta")
        d.vuote = 2
        val e = c.leggi(blob) as EsitoPassword.Illeggibile
        assertTrue(e.causa is ChiaveAssenteException)
        assertEquals(1, d.create)
        assertEquals("segreta", valore(c.leggi(blob)))
    }

    @Test
    fun `una sola risposta mancata si supera col secondo tentativo`() {
        val d = DepositoFinto()
        val c = CifrarioPassword(d)
        val blob = c.encrypt("segreta")
        d.vuote = 1
        assertEquals("segreta", valore(c.leggi(blob)))
        d.errori.add(IllegalStateException("occupato"))
        assertEquals("segreta", valore(c.leggi(blob)))
    }

    @Test
    fun `chiave cambiata o blob rovinato - illeggibile, senza eccezioni`() {
        val d = DepositoFinto()
        val c = CifrarioPassword(d)
        val blob = c.encrypt("segreta")
        d.crea()
        assertTrue(c.leggi(blob) is EsitoPassword.Illeggibile)
        assertTrue(c.leggi("enc:1:") is EsitoPassword.Illeggibile)
        assertTrue(c.leggi("enc:1:***") is EsitoPassword.Illeggibile)
    }

    @Test
    fun `assente e legacy in chiaro`() {
        val c = CifrarioPassword(DepositoFinto())
        assertSame(EsitoPassword.Assente, c.leggi(""))
        assertEquals("vecchia", valore(c.leggi("vecchia")))
    }

    @Test
    fun `cifrare - una chiave perduta si rifa', un errore qualunque no`() {
        val d = DepositoFinto()
        val c = CifrarioPassword(d)
        c.encrypt("una")
        repeat(2) { d.errori.add(IllegalStateException("occupato")) }
        assertThrows(IllegalStateException::class.java) { c.encrypt("due") }
        assertEquals(1, d.create)
        repeat(2) { d.errori.add(UnrecoverableKeyException()) }
        assertEquals("due", valore(c.leggi(c.encrypt("due"))))
        assertEquals(2, d.create)
    }

    @Test
    fun `l'esito non scrive la password nel testo`() {
        assertFalse("segreta" in EsitoPassword.Leggibile("segreta").toString())
    }

    @Test
    fun `riga sotto il campo`() {
        assertEquals(RigaPassword.NESSUNA, rigaPassword(null, "", false))
        assertEquals(RigaPassword.ASSENTE, rigaPassword(StatoPassword.ASSENTE, "", false))
        assertEquals(RigaPassword.SALVATA, rigaPassword(StatoPassword.LEGGIBILE, "", false))
        assertEquals(RigaPassword.ILLEGGIBILE, rigaPassword(StatoPassword.ILLEGGIBILE, "", false))
        assertEquals(RigaPassword.DA_RIMUOVERE, rigaPassword(StatoPassword.ILLEGGIBILE, "", true))
        assertEquals(RigaPassword.CONTEGGIO, rigaPassword(StatoPassword.ILLEGGIBILE, "x", true))
    }

    @Test
    fun `vuoto mantiene, rimuovi toglie, scritta vince e non si ripulisce`() {
        assertEquals("enc:1:abc", passwordDaSalvare("", "enc:1:abc", false))
        assertNull(passwordDaSalvare("", "enc:1:abc", true))
        assertEquals(" nuova ", passwordDaSalvare(" nuova ", "enc:1:abc", true))
        assertNull(passwordDaSalvare("", null, false))
    }
}
