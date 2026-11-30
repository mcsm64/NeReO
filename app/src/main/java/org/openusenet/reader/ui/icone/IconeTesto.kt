/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Le icone Material: Copyright Google LLC, Apache License 2.0.
 */
package org.openusenet.reader.ui.icone

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp

/*
 * 1.6.6 / 196 (vort3) — LE QUATTRO ICONE DI «A CAPO» E «GRANDEZZA DEL TESTO».
 *
 * ⚠️ NON hanno la stessa provenienza di IconeNeReO.kt. Quelle sono state lette
 * dal bytecode di material-icons-extended e confrontate nodo per nodo; questa
 * libreria non c'e' piu' nella cache di Gradle (la 1.5.2 l'ha tolta dalle
 * dipendenze), quindi qui i percorsi sono quelli SVG pubblici delle icone
 * Material omonime (WrapText, TextIncrease, TextDecrease, FormatSize), scritti
 * come stringa e letti da `addPathNodes`. Stessi attributi di `materialPath`.
 * *Previsione:* il disegno e' quello delle icone Material; da guardare a occhio
 * sul telefono al primo collaudo.
 */

private fun iconaMaterial(nome: String, percorso: String): ImageVector =
    ImageVector.Builder(
        name = nome,
        defaultWidth = Dp(24f),
        defaultHeight = Dp(24f),
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = false,
    )
        .addPath(
            pathData = addPathNodes(percorso),
            fill = SolidColor(Color.Black),
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
        )
        .build()

private var _wrapText: ImageVector? = null
private var _textIncrease: ImageVector? = null
private var _textDecrease: ImageVector? = null
private var _formatSize: ImageVector? = null

/** «A capo»: righe che tornano indietro con la freccia. */
val Icons.Filled.WrapText: ImageVector
    get() = _wrapText ?: iconaMaterial(
        "Filled.WrapText",
        "M4,19h6v-2H4v2zM20,5H4v2h16V5zM17,11H4v2h13.25c1.1,0 2,0.9 2,2s-0.9,2 -2,2H15v-2l-3,3 3,3v-2h2c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4z",
    ).also { _wrapText = it }

/** «Testo piu' grande»: una A col piu'. */
val Icons.Filled.TextIncrease: ImageVector
    get() = _textIncrease ?: iconaMaterial(
        "Filled.TextIncrease",
        "M0.99,19h2.42l1.27,-3.58h5.65L11.59,19h2.42L8.75,5h-2.5L0.99,19zM5.41,13.39L7.44,7.6h0.12l2.03,5.79H5.41zM20,11h3v2h-3v3h-2v-3h-3v-2h3V8h2V11z",
    ).also { _textIncrease = it }

/** «Testo piu' piccolo»: una A col meno. */
val Icons.Filled.TextDecrease: ImageVector
    get() = _textDecrease ?: iconaMaterial(
        "Filled.TextDecrease",
        "M0.99,19h2.42l1.27,-3.58h5.65L11.59,19h2.42L8.75,5h-2.5L0.99,19zM5.41,13.39L7.44,7.6h0.12l2.03,5.79H5.41zM23,11v2h-8v-2H23z",
    ).also { _textDecrease = it }

/** «Testo a grandezza normale»: due T, una grande e una piccola. */
val Icons.Filled.FormatSize: ImageVector
    get() = _formatSize ?: iconaMaterial(
        "Filled.FormatSize",
        "M9,4v3h5v12h3V7h5V4H9zM3,12h3v7h3v-7h3V9H3v3z",
    ).also { _formatSize = it }
