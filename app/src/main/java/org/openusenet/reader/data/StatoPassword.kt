/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7.5 / 207 (SiMcarD) — COSA DIRE SOTTO IL CAMPO PASSWORD DI UN SERVER.
 *
 * Il campo resta sempre vuoto (la password salvata non si carica mai nella
 * schermata), quindi l'utente non sapeva se una password c'era. Qui passa
 * solo l'esito, mai il valore. Kotlin puro: provata in StatoPasswordTest.
 */
package org.openusenet.reader.data

enum class StatoPassword { ASSENTE, LEGGIBILE, ILLEGGIBILE }

enum class RigaPassword {
    /** Stato non ancora letto: niente da dire. */
    NESSUNA,
    /** L'utente sta scrivendo: conteggio caratteri e avviso spazi (1.3.5). */
    CONTEGGIO,
    ASSENTE,
    SALVATA,
    ILLEGGIBILE,
    /** «Rimuovi password» confermato, in attesa di Salva. */
    DA_RIMUOVERE,
}

fun rigaPassword(stato: StatoPassword?, scritta: String, daRimuovere: Boolean): RigaPassword = when {
    scritta.isNotEmpty() -> RigaPassword.CONTEGGIO
    stato == null -> RigaPassword.NESSUNA
    stato == StatoPassword.ASSENTE -> RigaPassword.ASSENTE
    daRimuovere -> RigaPassword.DA_RIMUOVERE
    stato == StatoPassword.ILLEGGIBILE -> RigaPassword.ILLEGGIBILE
    else -> RigaPassword.SALVATA
}

/**
 * La password da salvare. Una password scritta vince su tutto; il campo vuoto
 * MANTIENE quella salvata ([salvata], gia' cifrata); per toglierla serve
 * «Rimuovi password».
 */
fun passwordDaSalvare(scritta: String, salvata: String?, daRimuovere: Boolean): String? = when {
    scritta.isNotBlank() -> scritta
    daRimuovere -> null
    else -> salvata
}
