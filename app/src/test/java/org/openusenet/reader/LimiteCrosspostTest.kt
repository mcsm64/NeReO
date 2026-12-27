/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openusenet.reader.data.ProblemaCrosspost
import org.openusenet.reader.data.SceltaFollowup
import org.openusenet.reader.data.problemaCrosspost
import org.openusenet.reader.ui.screens.extraPredefinitiCrosspost

/** 1.7.5 / 207: fino a 6 gruppi, Followup-To obbligatorio dal quarto. */
class LimiteCrosspostTest {
    private fun gruppi(n: Int) = (1..n).map { "g$it.test" }
    private val nessuna = SceltaFollowup.Nessuna

    @Test
    fun `fino a tre il Followup-To resta facoltativo`() {
        for (n in 1..3) assertNull(problemaCrosspost(gruppi(n), nessuna))
    }

    @Test
    fun `da quattro a sei serve un Followup-To`() {
        for (n in 4..6) {
            assertEquals(ProblemaCrosspost.SERVE_FOLLOWUP, problemaCrosspost(gruppi(n), nessuna))
            assertNull(problemaCrosspost(gruppi(n), SceltaFollowup.Gruppo("g2.test")))
            assertNull(problemaCrosspost(gruppi(n), SceltaFollowup.Poster))
        }
    }

    @Test
    fun `un Followup-To verso un gruppo tolto non basta`() {
        assertEquals(
            ProblemaCrosspost.SERVE_FOLLOWUP,
            problemaCrosspost(gruppi(4), SceltaFollowup.Gruppo("altrove.test")),
        )
    }

    @Test
    fun `oltre sei non si invia, nemmeno col Followup-To`() {
        assertEquals(ProblemaCrosspost.TROPPI_GRUPPI, problemaCrosspost(gruppi(7), SceltaFollowup.Poster))
    }

    @Test
    fun `doppioni e vuoti non contano`() {
        assertNull(problemaCrosspost(gruppi(3) + listOf(" g1.test ", ""), nessuna))
    }

    @Test
    fun `rispondendo se ne preselezionano al massimo tre`() {
        assertEquals(2, extraPredefinitiCrosspost(gruppi(6), "g1.test", tuttiIGruppi = true).size)
    }
}
