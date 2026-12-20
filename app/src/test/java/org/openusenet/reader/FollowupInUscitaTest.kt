/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.3 / 205 (Diedrich Ehlerding) — il Followup-To scritto da NeReO.
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openusenet.reader.data.SceltaFollowup
import org.openusenet.reader.data.followupInUscita
import org.openusenet.reader.data.opzioniFollowup
import org.openusenet.reader.data.sceltaFollowupValida

class FollowupInUscitaTest {

    private val due = listOf("de.test", "news.software.readers")

    @Test
    fun `nessuna scelta - nessuna intestazione`() {
        assertNull(followupInUscita(SceltaFollowup.Nessuna, due))
    }

    @Test
    fun `poster vale anche con un gruppo solo`() {
        assertEquals("poster", followupInUscita(SceltaFollowup.Poster, listOf("de.test")))
        assertEquals("poster", followupInUscita(SceltaFollowup.Poster, due))
    }

    @Test
    fun `il caso di Diedrich - crosspost su due, prosegue in uno`() {
        assertEquals(
            "news.software.readers",
            followupInUscita(SceltaFollowup.Gruppo("news.software.readers"), due),
        )
    }

    @Test
    fun `il nome si scrive come sta nei Newsgroups`() {
        assertEquals("de.test", followupInUscita(SceltaFollowup.Gruppo(" DE.test "), due))
    }

    @Test
    fun `un gruppo tolto dal crosspost non scrive niente`() {
        assertNull(followupInUscita(SceltaFollowup.Gruppo("it.test"), due))
    }

    @Test
    fun `con un gruppo solo un gruppo non si scrive`() {
        assertNull(followupInUscita(SceltaFollowup.Gruppo("de.test"), listOf("de.test")))
        assertNull(followupInUscita(SceltaFollowup.Gruppo("de.test"), listOf("de.test", "de.test ")))
    }

    @Test
    fun `opzioni con piu' gruppi - nessuna, i gruppi, poster`() {
        assertEquals(
            listOf(
                SceltaFollowup.Nessuna,
                SceltaFollowup.Gruppo("de.test"),
                SceltaFollowup.Gruppo("news.software.readers"),
                SceltaFollowup.Poster,
            ),
            opzioniFollowup(due),
        )
    }

    @Test
    fun `opzioni con un gruppo solo - nessuna e poster`() {
        assertEquals(
            listOf(SceltaFollowup.Nessuna, SceltaFollowup.Poster),
            opzioniFollowup(listOf("de.test")),
        )
    }

    @Test
    fun `la scelta decade se il gruppo esce dal crosspost`() {
        assertEquals(
            SceltaFollowup.Nessuna,
            sceltaFollowupValida(SceltaFollowup.Gruppo("news.software.readers"), listOf("de.test")),
        )
        assertEquals(SceltaFollowup.Poster, sceltaFollowupValida(SceltaFollowup.Poster, listOf("de.test")))
        assertEquals(
            SceltaFollowup.Gruppo("de.test"),
            sceltaFollowupValida(SceltaFollowup.Gruppo("de.test"), due),
        )
    }
}
