/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.4 / 206 (Diedrich Ehlerding) — rispondendo, un gruppo che non e'
 * nell'originale, per spostare una discussione fuori tema.
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.data.Group
import org.openusenet.reader.ui.screens.DestinazioneRisposta
import org.openusenet.reader.ui.screens.gruppiAggiungibili
import org.openusenet.reader.ui.screens.selettoreDisponibile

class GruppiAggiungibiliTest {
    private val bla = Group(id = 1, serverId = 10, name = "misc.bla", subscribed = true)
    private val blabla = Group(id = 2, serverId = 10, name = "misc.blabla", subscribed = true)
    private val test = Group(id = 3, serverId = 10, name = "alt.test", subscribed = true)
    private val altroServer = Group(id = 4, serverId = 20, name = "it.test", subscribed = true)
    private val tutti = listOf(bla, blabla, test, altroServer)

    @Test
    fun `il caso di Diedrich - misc_blabla si puo' aggiungere`() {
        val r = gruppiAggiungibili(tutti, bla.id, listOf("misc.bla"))
        assertEquals(listOf("alt.test", "misc.blabla"), r)
    }

    @Test
    fun `solo i gruppi dello stesso server`() {
        assertFalse("it.test" in gruppiAggiungibili(tutti, bla.id, listOf("misc.bla")))
        assertEquals(emptyList<String>(), gruppiAggiungibili(tutti, altroServer.id, listOf("it.test")))
    }

    @Test
    fun `i gruppi gia' offerti non si ripetono, maiuscole e spazi non contano`() {
        val r = gruppiAggiungibili(tutti, bla.id, listOf(" MISC.BLA ", "Misc.BlaBla"))
        assertEquals(listOf("alt.test"), r)
    }

    @Test
    fun `gruppo corrente sconosciuto - non si offre niente`() {
        assertTrue(gruppiAggiungibili(tutti, null, listOf("misc.bla")).isEmpty())
        assertTrue(gruppiAggiungibili(tutti, 99, listOf("misc.bla")).isEmpty())
    }

    @Test
    fun `doppioni e nomi vuoti tolti, ordine alfabetico`() {
        val lista = listOf(
            bla,
            Group(id = 5, serverId = 10, name = "Zeta.group", subscribed = true),
            Group(id = 6, serverId = 10, name = "alpha.group", subscribed = true),
            Group(id = 7, serverId = 10, name = "ALPHA.GROUP", subscribed = true),
            Group(id = 8, serverId = 10, name = "  ", subscribed = true),
        )
        assertEquals(listOf("alpha.group", "Zeta.group"), gruppiAggiungibili(lista, bla.id, listOf("misc.bla")))
    }

    @Test
    fun `icona dei gruppi - con un gruppo da aggiungere compare anche su un messaggio in un solo gruppo`() {
        val nessuna = DestinazioneRisposta.Nessuna
        assertFalse(selettoreDisponibile(nessuna, listOf("misc.bla"), "misc.bla"))
        assertTrue(selettoreDisponibile(nessuna, listOf("misc.bla"), "misc.bla", listOf("misc.blabla")))
    }
}
