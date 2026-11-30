/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.openusenet.reader.text.ModoACapo
import org.openusenet.reader.text.SCALE_CORPO
import org.openusenet.reader.text.modoACapo
import org.openusenet.reader.text.prossimoModoACapo
import org.openusenet.reader.text.puoIngrandire
import org.openusenet.reader.text.puoRimpicciolire
import org.openusenet.reader.text.scalaMeno
import org.openusenet.reader.text.scalaPiu

/** 1.6.6 / 196 (vort3): a capo e grandezza del testo dalla barra di lettura. */
class ModoTestoTest {

    @Test
    fun `il modo viene dalle due preferenze, nessun a capo vince`() {
        assertEquals(ModoACapo.ORIGINALE, modoACapo(riflusso = false, senzaACapo = false))
        assertEquals(ModoACapo.RIFLUSSO, modoACapo(riflusso = true, senzaACapo = false))
        assertEquals(ModoACapo.NESSUNO, modoACapo(riflusso = false, senzaACapo = true))
        assertEquals(ModoACapo.NESSUNO, modoACapo(riflusso = true, senzaACapo = true))
    }

    @Test
    fun `il giro - dal riflusso un tocco porta a nessun a capo, tre tocchi tornano al punto`() {
        assertEquals(ModoACapo.NESSUNO, prossimoModoACapo(ModoACapo.RIFLUSSO))
        assertEquals(ModoACapo.ORIGINALE, prossimoModoACapo(ModoACapo.NESSUNO))
        assertEquals(ModoACapo.RIFLUSSO, prossimoModoACapo(ModoACapo.ORIGINALE))
        for (m in ModoACapo.values()) {
            assertEquals(m, prossimoModoACapo(prossimoModoACapo(prossimoModoACapo(m))))
        }
    }

    @Test
    fun `la scala sale e scende di un gradino e si ferma ai capi`() {
        assertEquals(1.15f, scalaPiu(1.0f), 0f)
        assertEquals(0.9f, scalaMeno(1.0f), 0f)
        assertEquals(SCALE_CORPO.last(), scalaPiu(SCALE_CORPO.last()), 0f)
        assertEquals(SCALE_CORPO.first(), scalaMeno(SCALE_CORPO.first()), 0f)
        assertFalse(puoIngrandire(SCALE_CORPO.last()))
        assertFalse(puoRimpicciolire(SCALE_CORPO.first()))
        assertTrue(puoIngrandire(1.0f) && puoRimpicciolire(1.0f))
    }

    @Test
    fun `un valore fuori elenco si aggancia al gradino piu' vicino`() {
        assertEquals(1.3f, scalaPiu(1.2f), 0f)   // 1.2 sta su 1.15
        assertEquals(1.0f, scalaMeno(1.1f), 0f)  // 1.1 sta su 1.15
    }
}
