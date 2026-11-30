/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.6.6 / 197 (BIG Umberto): i letti e i seguiti di un backup aspettano i loro
 * messaggi, che su un telefono nuovo arrivano dopo il ripristino.
 */
package org.openusenet.reader

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.backup.Attesa
import org.openusenet.reader.backup.AttesaRipristino
import org.openusenet.reader.backup.GIORNI_ATTESA
import org.openusenet.reader.backup.applicaAttesa
import org.openusenet.reader.backup.attesaScaduta
import org.openusenet.reader.backup.leggiAttesa
import org.openusenet.reader.backup.scriviAttesa
import org.openusenet.reader.backup.unisciAttesa
import org.openusenet.reader.data.Article

class AttesaRipristinoTest {
    private fun art(mid: String, letto: Boolean = false, seguito: Boolean = false) = Article(
        groupId = 1, number = 1, messageId = mid, subject = "s",
        fromField = "A <a@x>", dateEpoch = 1, read = letto, watched = seguito,
    )

    @Test
    fun `telefono nuovo - chi arriva nasce letto o seguito`() {
        val attesa = Attesa(setOf("<l@x>"), setOf("<s@x>"), 0)
        val esito = applicaAttesa(listOf(art("<l@x>"), art("<s@x>"), art("<altro@x>")), attesa)
        assertTrue(esito[0].read); assertFalse(esito[0].watched)
        assertTrue(esito[1].watched); assertFalse(esito[1].read)
        assertFalse(esito[2].read); assertFalse(esito[2].watched)
    }

    @Test
    fun `niente torna da leggere e un'attesa vuota non tocca la lista`() {
        val gia = listOf(art("<a@x>", letto = true, seguito = true))
        assertSame(gia, applicaAttesa(gia, Attesa(emptySet(), emptySet(), 0)))
        val esito = applicaAttesa(gia, Attesa(setOf("<b@x>"), emptySet(), 0))
        assertTrue(esito[0].read); assertTrue(esito[0].watched)
    }

    @Test
    fun `due ripristini si sommano e la scadenza riparte`() {
        val prima = unisciAttesa(null, listOf("<a@x>"), emptyList(), 100)
        val dopo = unisciAttesa(prima, listOf("<b@x>", " "), listOf("<s@x>"), 200)
        assertEquals(setOf("<a@x>", "<b@x>"), dopo.letti)
        assertEquals(setOf("<s@x>"), dopo.seguiti)
        assertEquals(200, dopo.dalEpoch)
    }

    @Test
    fun `scade dopo trenta giorni`() {
        val a = Attesa(setOf("<a@x>"), emptySet(), 1_000)
        assertFalse(attesaScaduta(a, 1_000 + GIORNI_ATTESA * 86_400L))
        assertTrue(attesaScaduta(a, 1_000 + GIORNI_ATTESA * 86_400L + 1))
    }

    @Test
    fun `il file si rilegge uguale, e un file estraneo non vale niente`() {
        val a = Attesa(setOf("<a@x>", "<b@y>"), setOf("<s@x>"), 12_345)
        assertEquals(a, leggiAttesa(scriviAttesa(a)))
        assertEquals(a, leggiAttesa(scriviAttesa(a).replace("\n", "\r\n")))
        assertNull(leggiAttesa("{\"openusenet_backup\":5}"))
        assertNull(leggiAttesa(""))
    }

    @Test
    fun `sul disco - sopravvive al riavvio, poi scade e il file sparisce`() {
        val cartella = Files.createTempDirectory("attesa").toFile()
        AttesaRipristino.init(cartella)
        assertNull(AttesaRipristino.corrente(1_000))
        AttesaRipristino.aggiungi(listOf("<a@x>"), listOf("<s@x>"), 1_000)
        // «riavvio»: la memoria si svuota, resta il file
        AttesaRipristino.init(cartella)
        val riletta = AttesaRipristino.corrente(1_000)!!
        assertEquals(setOf("<a@x>"), riletta.letti)
        assertEquals(setOf("<s@x>"), riletta.seguiti)
        assertNull(AttesaRipristino.corrente(1_000 + GIORNI_ATTESA * 86_400L + 1))
        assertFalse(cartella.listFiles()!!.any { it.name.startsWith("attesa_ripristino") && !it.name.endsWith(".tmp") })
    }

    @Test
    fun `un backup senza letti ne' seguiti non crea il file`() {
        val cartella = Files.createTempDirectory("attesa").toFile()
        AttesaRipristino.init(cartella)
        AttesaRipristino.aggiungi(emptyList(), emptyList(), 1_000)
        assertNull(AttesaRipristino.corrente(1_000))
        assertTrue(cartella.listFiles()!!.isEmpty())
    }
}
