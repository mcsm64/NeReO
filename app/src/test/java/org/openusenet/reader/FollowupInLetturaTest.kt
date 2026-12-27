/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Test
import org.openusenet.reader.ui.screens.DestinazioneRisposta
import org.openusenet.reader.ui.screens.followupDaMostrare

/** 1.7.5 / 207: il Followup-To dell'autore mostrato a chi legge. */
class FollowupInLetturaTest {
    private fun h(gruppi: String, fu: String?) =
        "From: x@x\nNewsgroups: $gruppi\n" + (fu?.let { "Followup-To: $it\n" } ?: "") + "Subject: A"

    @Test
    fun `senza intestazione, o non ancora scaricata, tace`() {
        assertEquals(DestinazioneRisposta.Nessuna, followupDaMostrare(h("a.uno", null)))
        assertEquals(DestinazioneRisposta.Nessuna, followupDaMostrare(null))
    }

    @Test
    fun `se ripete i gruppi del messaggio tace`() {
        assertEquals(DestinazioneRisposta.Nessuna, followupDaMostrare(h("a.uno,b.due", "B.due, a.uno")))
    }

    @Test
    fun `altri gruppi, o solo una parte, si dicono`() {
        assertEquals(DestinazioneRisposta.Gruppi(listOf("c.tre")), followupDaMostrare(h("a.uno", "c.tre")))
        assertEquals(DestinazioneRisposta.Gruppi(listOf("a.uno")), followupDaMostrare(h("a.uno,b.due", "a.uno")))
    }

    @Test
    fun `poster si dice`() {
        assertEquals(DestinazioneRisposta.SoloAutore, followupDaMostrare(h("a.uno", "poster")))
    }
}
