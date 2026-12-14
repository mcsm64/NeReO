/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.nntp.CancelLock

/**
 * 1.7.1 / 201 (Bingo3331, con HAL): Cancel-Lock e Cancel-Key, RFC 8315.
 * I vettori sono quelli del §5.1 e del §5.2 della RFC, ricontrollati con Python.
 */
class CancelLockTest {

    private val mid = "<12345@mid.example>"

    @Test
    fun `RFC 8315 §5_1 - senza uid`() {
        val k = CancelLock.chiave("ExampleSecret".toByteArray(), mid)
        assertEquals("qv1VXHYiCGjkX/N1nhfYKcAeUn8bCVhrWhoKuBSnpMA=", k)
        assertEquals("s/pmK/3grrz++29ce2/mQydzJuc7iqHn1nqcJiQTPMc=", CancelLock.lucchetto(k))
        assertEquals("Cancel-Lock: sha256:s/pmK/3grrz++29ce2/mQydzJuc7iqHn1nqcJiQTPMc=",
            CancelLock.rigaLock("ExampleSecret".toByteArray(), mid))
        assertEquals(listOf("Cancel-Key: sha256:qv1VXHYiCGjkX/N1nhfYKcAeUn8bCVhrWhoKuBSnpMA="),
            CancelLock.righeKey(listOf("ExampleSecret".toByteArray()), mid))
    }

    @Test
    fun `RFC 8315 §5_2 - con uid`() {
        val k = CancelLock.chiave("AnotherSecret".toByteArray(), mid, uid = "JaneDoe")
        assertEquals("yM0ep490Fzt83CLYYAytm3S2HasHhYG4LAeAlmuSEys=", k)
        assertEquals("NSBTz7BfcQFTCen+U4lQ0VS8VIlZao2b8mxD/xJaaeE=", CancelLock.lucchetto(k))
    }

    @Test
    fun `RFC 8315 §5_3 - coppia di controllo`() =
        assertEquals("RrKLp7YCQc9T8HmgSbxwIDlnCDWsgy1awqtiDuhedRo=",
            CancelLock.lucchetto("sSkDke97Dh78/d+Diu1i3dQ2Fp/EMK3xE2GfEqZlvK8="))

    @Test
    fun `piu' segreti - una Cancel-Key sola, una chiave per riga`() {
        val a = CancelLock.nuovoSegreto(); val b = CancelLock.nuovoSegreto()
        val righe = CancelLock.righeKey(listOf(a, b, a), mid)
        assertEquals(2, righe.size)
        assertTrue(righe[0].startsWith("Cancel-Key: sha256:"))
        assertTrue(righe[1].startsWith(" sha256:"))
        assertEquals(1, righe.count { it.startsWith("Cancel-Key:") })
    }

    @Test
    fun `nessun segreto - nessuna Cancel-Key`() =
        assertTrue(CancelLock.righeKey(emptyList(), mid).isEmpty())

    @Test
    fun `il lucchetto dipende dal Message-ID`() {
        val s = CancelLock.nuovoSegreto()
        assertNotEquals(CancelLock.rigaLock(s, mid), CancelLock.rigaLock(s, "<altro@mid.example>"))
    }

    @Test
    fun `segreto - 32 byte, codifica e decodifica`() {
        val s = CancelLock.nuovoSegreto()
        assertEquals(32, s.size)
        assertTrue(s.contentEquals(CancelLock.decodifica(CancelLock.codifica(s))))
        assertNull(CancelLock.decodifica("non base64 !!"))
        assertNull(CancelLock.decodifica("YWJj")) // 3 byte: troppo corto
    }
}
