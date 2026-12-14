/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.openusenet.reader.nntp.MESSAGE_ID_MAX
import org.openusenet.reader.nntp.NntpClient
import org.openusenet.reader.nntp.NntpException
import org.openusenet.reader.nntp.dominioPerMessageId
import org.openusenet.reader.nntp.inviaConMessageId
import org.openusenet.reader.nntp.messageIdProposto
import org.openusenet.reader.nntp.nuovoMessageId
import java.io.IOException
import java.util.UUID

/** 1.6.7 / 198 (Bingo3331 e HAL): il Message-ID scritto da NeReO prima del POST. */
class InvioConMessageIdTest {

    // ------------------------------------------------------------ generatore

    private val fisso = UUID.fromString("d758ee48-63b7-45d8-836c-7bc9c632b7f3")

    @Test
    fun `forma - UUID e dominio del From, minuscolo`() =
        assertEquals("<$fisso@example.it>", nuovoMessageId("Marco@Example.IT", { fisso }))

    @Test
    fun `mai nereo nel Message-ID`() {
        val id = nuovoMessageId("a@b.it")!!
        assertTrue(!id.contains("nereo", ignoreCase = true))
        assertTrue(Regex("<[0-9a-f-]{36}@b\\.it>").matches(id))
    }

    @Test
    fun `due Message-ID non sono mai uguali`() =
        assertEquals(1000, (1..1000).map { nuovoMessageId("a@b.it") }.toSet().size)

    @Test
    fun `un indirizzo finto ma lecito va bene - invalid`() =
        assertEquals("invalid.com", dominioPerMessageId("invalid@invalid.com"))

    @Test
    fun `senza un dominio valido nessun Message-ID - lo scrivera' il server`() {
        for (e in listOf("", "senza-chiocciola", "a@", "@b.it", "a@b..it", "a@-b.it", "a@b.it>", "a@b c.it", "a@[1.2.3.4]")) {
            assertNull(e, nuovoMessageId(e))
        }
    }

    @Test
    fun `oltre 250 ottetti nessun Message-ID`() {
        val lungo = "a@" + List(40) { "abcdefg" }.joinToString(".")
        assertNull(nuovoMessageId(lungo))
        assertTrue(nuovoMessageId("a@b.it")!!.length <= MESSAGE_ID_MAX)
    }

    // ------------------------------------------------------------ server finto

    /**
     * Un server NNTP che conosce POST e STAT. [esitiPost]: la risposta a ciascun
     * articolo, in ordine; "chiudi" = nessuna risposta, connessione chiusa.
     * [stat]: la risposta a STAT per Message-ID.
     */
    private class Finto(val esitiPost: List<String>, val stat: String, val inizioPost: String = "340 manda") {
        val articoli = ArrayList<List<String>>()
        val comandi = ArrayList<String>()
    }

    private fun conFinto(f: Finto, prova: suspend (NntpClient) -> Unit) {
        val presa = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val filo = Thread {
            runCatching {
                presa.accept().use { s ->
                    val w = s.getOutputStream().bufferedWriter(Charsets.ISO_8859_1)
                    val r = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    w.write("200 finto\r\n"); w.flush()
                    val esiti = ArrayDeque(f.esitiPost)
                    while (true) {
                        val cmd = r.readLine() ?: break
                        f.comandi.add(cmd)
                        when {
                            cmd == "POST" -> {
                                w.write(f.inizioPost + "\r\n"); w.flush()
                                if (!f.inizioPost.startsWith("340")) continue
                                val righe = ArrayList<String>()
                                while (true) {
                                    val riga = r.readLine() ?: break
                                    if (riga == ".") break
                                    righe.add(riga)
                                }
                                f.articoli.add(righe)
                                val esito = esiti.removeFirstOrNull() ?: "240 ok"
                                if (esito == "chiudi") break
                                w.write("$esito\r\n")
                            }
                            cmd.startsWith("STAT <") -> w.write(f.stat + "\r\n")
                            cmd.startsWith("QUIT") -> { w.write("205 ciao\r\n"); w.flush(); break }
                            else -> w.write("500 sconosciuto\r\n")
                        }
                        w.flush()
                    }
                }
            }
        }
        filo.isDaemon = true
        filo.start()
        try {
            NntpClient("127.0.0.1", presa.localPort).use { c -> c.connect(); runBlocking { prova(c) } }
        } finally {
            presa.close()
        }
    }

    private val intestazioni = listOf("From: a <a@b.it>", "Newsgroups: it.test", "Subject: prova")
    private val corpo = listOf("ciao")
    private val id = "<$fisso@b.it>"
    private fun haId(articolo: List<String>) = articolo.any { it.startsWith("Message-ID:") }

    @Test
    fun `240 - il Message-ID va in testa e torna al chiamante`() {
        val f = Finto(listOf("240 Article Posted"), "223 0 $id")
        conFinto(f) { c ->
            assertEquals(id, inviaConMessageId(c, intestazioni, corpo, id) { fail("non serve"); null })
        }
        assertEquals(1, f.articoli.size)
        assertEquals("Message-ID: $id", f.articoli[0][0])
    }

    @Test
    fun `441 ma STAT 223 - c'era gia', nessun secondo invio`() {
        val f = Finto(listOf("441 duplicate"), "223 0 $id")
        conFinto(f) { c -> assertEquals(id, inviaConMessageId(c, intestazioni, corpo, id) { null }) }
        assertEquals(1, f.articoli.size)
    }

    @Test
    fun `441 e STAT 430 - si rimanda senza Message-ID`() {
        val f = Finto(listOf("441 bad message-id", "240 ok"), "430 no such article")
        conFinto(f) { c -> assertNull(inviaConMessageId(c, intestazioni, corpo, id) { null }) }
        assertEquals(2, f.articoli.size)
        assertTrue(haId(f.articoli[0]))
        assertTrue(!haId(f.articoli[1]))
    }

    @Test
    fun `441 anche senza Message-ID - l'errore arriva all'utente`() {
        val f = Finto(listOf("441 bad message-id", "441 line too long"), "430 no such article")
        conFinto(f) { c ->
            try {
                inviaConMessageId(c, intestazioni, corpo, id) { null }
                fail("doveva fallire")
            } catch (e: NntpException) {
                assertEquals(441, e.code)
            }
        }
        assertEquals(2, f.articoli.size)
    }

    @Test
    fun `440 al POST - niente reinvio, l'errore resta`() {
        val f = Finto(emptyList(), "430 no such article", inizioPost = "440 posting not permitted")
        conFinto(f) { c ->
            try {
                inviaConMessageId(c, intestazioni, corpo, id) { null }
                fail("doveva fallire")
            } catch (e: NntpException) {
                assertEquals(440, e.code)
            }
        }
        assertEquals(1, f.comandi.count { it == "POST" })
    }

    @Test
    fun `connessione caduta dopo il punto - c'e' sul server, e' un successo`() {
        val f = Finto(listOf("chiudi"), "223 0 $id")
        var chiesto: String? = null
        conFinto(f) { c ->
            assertEquals(id, inviaConMessageId(c, intestazioni, corpo, id) { chiesto = it; true })
        }
        assertEquals(id, chiesto)
        assertEquals(1, f.articoli.size)
    }

    @Test
    fun `connessione caduta e articolo assente - errore, nessun reinvio`() {
        val f = Finto(listOf("chiudi"), "430 no such article")
        conFinto(f) { c ->
            try {
                inviaConMessageId(c, intestazioni, corpo, id) { false }
                fail("doveva fallire")
            } catch (e: IOException) {
                assertTrue(e !is NntpException)
            }
        }
        assertEquals(1, f.articoli.size)
    }

    @Test
    fun `senza Message-ID - come prima della 1_6_7`() {
        val f = Finto(listOf("240 ok"), "430 no such article")
        conFinto(f) { c -> assertNull(inviaConMessageId(c, intestazioni, corpo, null) { null }) }
        assertTrue(!haId(f.articoli[0]))
    }

    // ------------------------------------- 1.7.1 / 201 (BIG Umberto): il 340 di INN

    @Test
    fun `340 di INN - si prende il Message-ID raccomandato`() {
        assertEquals("<10ab2c\$1@news.example.org>",
            messageIdProposto("Ok, recommended message-ID <10ab2c\$1@news.example.org>"))
        assertEquals("<x@y>", messageIdProposto("Ok, recommended Message-ID <x@y>"))
    }

    @Test
    fun `340 senza Message-ID - niente`() {
        for (t in listOf("Send article", "manda", "", "Input article; end with <CR-LF>.<CR-LF>",
                         "<senza-chiocciola>", "<a b@c>", "<a@b@c>", "<@b>", "<a@>")) {
            assertNull(t, messageIdProposto(t))
        }
    }

    @Test
    fun `340 con un Message-ID oltre 250 ottetti - niente`() =
        assertNull(messageIdProposto("Ok <" + "a".repeat(250) + "@b>"))

    @Test
    fun `server che propone - si usa il suo, non il nostro`() {
        val suo = "<suo123@news.example.org>"
        val f = Finto(listOf("240 ok"), "430 no", inizioPost = "340 Ok, recommended message-ID $suo")
        conFinto(f) { c ->
            assertEquals(suo, inviaConMessageId(c, intestazioni, corpo, id) { fail("non serve"); null })
        }
        assertEquals("Message-ID: $suo", f.articoli[0][0])
        assertEquals(1, f.articoli[0].count { it.startsWith("Message-ID:") })
    }

    @Test
    fun `server che propone e From senza dominio - si usa il suo`() {
        val suo = "<suo456@news.example.org>"
        val f = Finto(listOf("240 ok"), "430 no", inizioPost = "340 Ok, recommended message-ID $suo")
        conFinto(f) { c -> assertEquals(suo, inviaConMessageId(c, intestazioni, corpo, null) { null }) }
        assertEquals("Message-ID: $suo", f.articoli[0][0])
    }

    // ------------------------- 1.7.1 / 201 (Bingo3331): Cancel-Lock sul Message-ID usato

    private val perId: (String) -> List<String> = { listOf("Cancel-Lock: per $it") }

    @Test
    fun `Cancel-Lock - legato al nostro Message-ID`() {
        val f = Finto(listOf("240 ok"), "223 0 $id")
        conFinto(f) { c -> inviaConMessageId(c, intestazioni, corpo, id, perId) { null } }
        assertEquals("Cancel-Lock: per $id", f.articoli[0][1])
    }

    @Test
    fun `Cancel-Lock - legato al Message-ID proposto dal server`() {
        val suo = "<suo789@news.example.org>"
        val f = Finto(listOf("240 ok"), "430 no", inizioPost = "340 Ok, recommended message-ID $suo")
        conFinto(f) { c -> inviaConMessageId(c, intestazioni, corpo, id, perId) { null } }
        assertEquals(listOf("Cancel-Lock: per $suo"), f.articoli[0].filter { it.startsWith("Cancel-Lock:") })
    }

    @Test
    fun `Cancel-Lock - assente nel reinvio senza Message-ID e senza dominio`() {
        val f = Finto(listOf("441 bad message-id", "240 ok"), "430 no such article")
        conFinto(f) { c -> inviaConMessageId(c, intestazioni, corpo, id, perId) { null } }
        assertTrue(f.articoli[0].any { it.startsWith("Cancel-Lock:") })
        assertTrue(f.articoli[1].none { it.startsWith("Cancel-Lock:") })
        val g = Finto(listOf("240 ok"), "430 no")
        conFinto(g) { c -> inviaConMessageId(c, intestazioni, corpo, null, perId) { null } }
        assertTrue(g.articoli[0].none { it.startsWith("Cancel-Lock:") })
    }
}
