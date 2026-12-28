/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.data.ProblemaCrosspost
import org.openusenet.reader.data.SceltaFollowup
import org.openusenet.reader.data.eGruppoItaliano
import org.openusenet.reader.data.massimoCrosspost
import org.openusenet.reader.data.postoNelCrosspost
import org.openusenet.reader.data.problemaCrosspost
import org.openusenet.reader.ui.screens.extraPredefinitiCrosspost

/** 1.7.5 / 207 e 1.7.6 / 208: 3 di serie, 6 a richiesta, sempre 3 nei gruppi italiani. */
class LimiteCrosspostTest {
    private fun gruppi(n: Int) = (1..n).map { "g$it.test" }
    private val nessuna = SceltaFollowup.Nessuna

    @Test
    fun `fino a tre il Followup-To resta facoltativo`() {
        for (n in 1..3) assertNull(problemaCrosspost(gruppi(n), nessuna, esteso = true))
    }

    @Test
    fun `da quattro a sei serve un Followup-To`() {
        for (n in 4..6) {
            assertEquals(ProblemaCrosspost.SERVE_FOLLOWUP, problemaCrosspost(gruppi(n), nessuna, esteso = true))
            assertNull(problemaCrosspost(gruppi(n), SceltaFollowup.Gruppo("g2.test"), esteso = true))
            assertNull(problemaCrosspost(gruppi(n), SceltaFollowup.Poster, esteso = true))
        }
    }

    @Test
    fun `un Followup-To verso un gruppo tolto non basta`() {
        assertEquals(
            ProblemaCrosspost.SERVE_FOLLOWUP,
            problemaCrosspost(gruppi(4), SceltaFollowup.Gruppo("altrove.test"), esteso = true),
        )
    }

    @Test
    fun `oltre sei non si invia, nemmeno col Followup-To`() {
        assertEquals(ProblemaCrosspost.TROPPI_GRUPPI, problemaCrosspost(gruppi(7), SceltaFollowup.Poster, esteso = true))
    }

    @Test
    fun `doppioni e vuoti non contano`() {
        assertNull(problemaCrosspost(gruppi(3) + listOf(" g1.test ", ""), nessuna, esteso = true))
    }

    @Test
    fun `rispondendo se ne preselezionano al massimo tre`() {
        assertEquals(2, extraPredefinitiCrosspost(gruppi(6), "g1.test", tuttiIGruppi = true).size)
    }

    @Test
    fun `di serie il massimo e' tre, anche fuori dall'Italia e col Followup-To`() {
        assertNull(problemaCrosspost(gruppi(3), nessuna, esteso = false))
        for (n in 4..7) assertEquals(
            ProblemaCrosspost.TROPPI_GRUPPI,
            problemaCrosspost(gruppi(n), SceltaFollowup.Poster, esteso = false),
        )
    }

    @Test
    fun `le quattro gerarchie italiane si riconoscono`() {
        for (g in listOf("it.test", "it-alt.test", "italia.roma.discussioni", "free.it.python", " IT.Test ")) {
            assertTrue(g, eGruppoItaliano(g))
        }
    }

    @Test
    fun `i nomi che somigliano non sono italiani`() {
        for (g in listOf("item.x", "italy.x", "free.test", "free.italy.x", "alt.it.x", "comp.it.x", "it", "")) {
            assertFalse(g, eGruppoItaliano(g))
        }
    }

    @Test
    fun `basta un gruppo italiano e il massimo resta tre`() {
        for (it in listOf("it.test", "it-alt.test", "italia.test", "free.it.test")) {
            assertEquals(3, massimoCrosspost(gruppi(2) + it, esteso = true))
            assertNull(problemaCrosspost(gruppi(2) + it, nessuna, esteso = true))
            assertEquals(
                ProblemaCrosspost.TROPPI_GRUPPI,
                problemaCrosspost(gruppi(3) + it, SceltaFollowup.Poster, esteso = true),
            )
        }
        assertEquals(6, massimoCrosspost(gruppi(2), esteso = true))
    }

    @Test
    fun `nel selettore un gruppo italiano entra solo fino a tre`() {
        assertTrue(postoNelCrosspost("it.test", gruppi(2), esteso = true))
        assertFalse(postoNelCrosspost("it.test", gruppi(3), esteso = true))
        assertTrue(postoNelCrosspost("altro.test", gruppi(5), esteso = true))
        assertFalse(postoNelCrosspost("altro.test", gruppi(6), esteso = true))
        assertFalse(postoNelCrosspost("altro.test", gruppi(2) + "it.test", esteso = true))
        assertFalse(postoNelCrosspost("altro.test", gruppi(3), esteso = false))
    }
}
