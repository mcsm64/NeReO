/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.data.Draft
import org.openusenet.reader.ui.BozzaAutomatica

/** 1.7.5 / 207: la bozza automatica comune alle due schermate di scrittura. */
class BozzaAutomaticaTest {
    private val salvate = mutableMapOf<Long, Draft>()
    private var prossimo = 1L
    private var adesso = Draft(groupId = 7, subject = "Re: A", body = "> ciao\n\n", fromName = "M", fromEmail = "m@x")
    private var guasto = false

    private fun nuova(id: Long = 0L) = BozzaAutomatica(
        id,
        scrivi = { d ->
            if (guasto) error("disco pieno")
            val i = if (d.id > 0) d.id else prossimo++
            salvate[i] = d.copy(id = i)
            i
        },
        cancella = { salvate.remove(it) },
        leggi = { adesso },
    )

    private fun scrivo(t: String) { adesso = adesso.copy(body = t) }

    @Test fun `una risposta non toccata non diventa una bozza`() = runBlocking {
        val b = nuova().apply { aperta() }
        assertFalse(b.salvaSeServe())
        assertTrue(salvate.isEmpty())
    }

    @Test fun `prima che la schermata sia pronta non si salva`() = runBlocking {
        scrivo("a meta'")
        assertFalse(nuova().salvaSeServe())
    }

    @Test fun `chi esce ritrova il testo in una bozza sola`() = runBlocking {
        val b = nuova().apply { aperta() }
        scrivo("inizio")
        assertTrue(b.salvaSeServe())
        scrivo("inizio e seguito")
        assertTrue(b.salvaSeServe())
        assertEquals(listOf("inizio e seguito"), salvate.values.map { it.body })
    }

    @Test fun `senza gruppo non si salva`() = runBlocking {
        adesso = adesso.copy(groupId = 0)
        val b = nuova().apply { aperta() }
        scrivo("testo")
        assertFalse(b.salvaSeServe())
    }

    @Test fun `spedito non risorge`() = runBlocking {
        val b = nuova().apply { aperta() }
        scrivo("parte")
        b.invioParte()
        assertEquals(1, salvate.size)
        b.elimina()
        assertFalse(b.salvaSeServe())
        assertFalse(b.salva())
        assertTrue(salvate.isEmpty())
    }

    @Test fun `invio fallito tiene la bozza e riprende a salvare`() = runBlocking {
        val b = nuova().apply { aperta() }
        scrivo("parte")
        b.invioParte()
        b.invioFallito()
        scrivo("corretto")
        assertTrue(b.salvaSeServe())
        assertEquals(listOf("corretto"), salvate.values.map { it.body })
    }

    @Test fun `scarta toglie la bozza ripresa`() = runBlocking {
        salvate[5] = adesso.copy(id = 5)
        val b = nuova(5).apply { aperta() }
        b.elimina()
        assertTrue(salvate.isEmpty())
    }

    @Test fun `un salvataggio non riuscito non passa per riuscito`() = runBlocking {
        val b = nuova().apply { aperta() }
        scrivo("testo")
        guasto = true
        assertFalse(b.salvaSeServe())
        guasto = false
        assertTrue(b.salvaSeServe())
    }

    @Test fun `scartare durante un salvataggio non lascia la bozza`() = runBlocking {
        val via = CompletableDeferred<Unit>()
        val b = BozzaAutomatica(0, scrivi = { d -> via.await(); salvate[1] = d; 1L }, cancella = { salvate.remove(it) }, leggi = { adesso })
        b.aperta()
        scrivo("in volo")
        val salvataggio = async { b.salvaSeServe() }
        yield()
        val scarto = async { b.elimina() }
        yield()
        via.complete(Unit)
        salvataggio.await(); scarto.await()
        assertTrue(salvate.isEmpty())
    }
}
