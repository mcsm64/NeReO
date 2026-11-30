/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.6.6 / 197 (BIG Umberto, prova del 25/11): il seguito segue il Message-ID.
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.data.Article
import org.openusenet.reader.data.MessaggioRiferimenti
import org.openusenet.reader.data.ereditaSeguito
import org.openusenet.reader.data.idPerEreditaSeguito
import org.openusenet.reader.data.radiciDiscussione

class SeguitoPerMessageIdTest {
    private fun art(mid: String, refs: String = "", seguito: Boolean = false) = Article(
        groupId = 3, number = 1, messageId = mid, subject = "ovunque sarai",
        fromField = "roby <roby@x>", dateEpoch = 1, references = refs, watched = seguito,
    )

    // Il Message-ID vero di roby, con due @: deve funzionare come gli altri.
    private val radice = "<11ctliu\$eue\$1@localnet@news.corradoroberto.it>"

    @Test
    fun `la radice arrivata su un altro server eredita dalla propria copia`() {
        val esito = ereditaSeguito(listOf(art(radice), art("<r@x>", radice)), setOf(radice))
        assertTrue(esito[0].watched)
        assertTrue(esito[1].watched)
    }

    @Test
    fun `una risposta eredita dai messaggi a cui risponde, come prima`() {
        val esito = ereditaSeguito(listOf(art("<r2@x>", "$radice <r@x>")), setOf("<r@x>"))
        assertTrue(esito[0].watched)
    }

    @Test
    fun `niente seguito altrove - la lista resta quella, e nessuno perde la stella`() {
        val arrivati = listOf(art("<a@x>"), art("<b@x>", seguito = true))
        assertSame(arrivati, ereditaSeguito(arrivati, emptySet()))
        val esito = ereditaSeguito(arrivati, setOf("<altro@x>"))
        assertFalse(esito[0].watched)
        assertTrue(esito[1].watched)
    }

    @Test
    fun `al database si chiedono i propri id e quelli nominati, non quelli dei gia' seguiti`() {
        val ids = idPerEreditaSeguito(listOf(art("<r@x>", radice), art("<s@x>", radice, seguito = true)))
        assertEquals(listOf("<r@x>", radice), ids)
    }

    @Test
    fun `la radice della discussione - dalle References, o il proprio id`() {
        val righe = listOf(
            MessaggioRiferimenti(radice, ""),
            MessaggioRiferimenti("<r@x>", radice),
            MessaggioRiferimenti("<r2@x>", "$radice <r@x>"),
        )
        assertEquals(setOf(radice), radiciDiscussione(righe))
        // la radice non scaricata qui: la si trova lo stesso, dalle risposte
        assertEquals(setOf(radice), radiciDiscussione(righe.drop(1)))
    }
}
