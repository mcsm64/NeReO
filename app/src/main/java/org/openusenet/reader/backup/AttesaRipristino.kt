/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.openusenet.reader.backup

import java.io.File
import org.openusenet.reader.data.Article

/**
 * 1.6.6 / 197 (BIG Umberto, su Usenet; piano B di Marco, 25/11) — I LETTI E I
 * SEGUITI DI UN BACKUP CHE ASPETTANO I LORO MESSAGGI.
 *
 * Su un telefono nuovo il ripristino trova il database vuoto: i messaggi
 * arrivano DOPO, con la sincronizzazione. Segnare «letto» o «seguito» solo cio'
 * che c'e' (come facevano i seguiti fino alla 1.6.5) non serve proprio nel caso
 * vero. Qui si tengono da parte i Message-ID del backup, e chi arriva fra loro
 * nasce letto e/o seguito.
 *
 * PERCHE' UN FILE E NON UNA TABELLA: una tabella vorrebbe la migrazione 13->14,
 * e la regola del progetto vuole la migrazione da sola in una build. Se il file
 * si perde, si perde solo l'attesa, non i dati.
 *
 * Nessuna voce si toglie quando viene applicata: lo stesso Message-ID puo'
 * arrivare piu' volte (crosspost, stesso gruppo su un altro server). L'attesa
 * intera scade [GIORNI_ATTESA] giorni dopo l'ultimo ripristino, e allora il
 * file sparisce.
 */
data class Attesa(val letti: Set<String>, val seguiti: Set<String>, val dalEpoch: Long) {
    val vuota: Boolean get() = letti.isEmpty() && seguiti.isEmpty()
}

/** *Previsione:* abbastanza per reiscriversi e aggiornare tutti i gruppi. */
const val GIORNI_ATTESA = 30

fun unisciAttesa(vecchia: Attesa?, letti: Collection<String>, seguiti: Collection<String>, oraEpoch: Long): Attesa =
    Attesa(
        letti = (vecchia?.letti.orEmpty() + letti.filter { it.isNotBlank() }).toSet(),
        seguiti = (vecchia?.seguiti.orEmpty() + seguiti.filter { it.isNotBlank() }).toSet(),
        dalEpoch = oraEpoch,
    )

fun attesaScaduta(a: Attesa, oraEpoch: Long, giorni: Int = GIORNI_ATTESA): Boolean =
    oraEpoch - a.dalEpoch > giorni * 86_400L

/** Chi arriva ed e' nell'attesa nasce letto e/o seguito. Niente torna da leggere. */
fun applicaAttesa(articoli: List<Article>, attesa: Attesa): List<Article> {
    if (attesa.vuota) return articoli
    return articoli.map { a ->
        val letto = !a.read && a.messageId in attesa.letti
        val seguito = !a.watched && a.messageId in attesa.seguiti
        if (letto || seguito) a.copy(read = a.read || letto, watched = a.watched || seguito) else a
    }
}

private const val INTESTAZIONE = "NeReO-attesa 1"

/** Una riga per voce: «L <id>» letto, «S <id>» seguito. Un Message-ID non contiene a-capo. */
fun scriviAttesa(a: Attesa): String = buildString {
    append(INTESTAZIONE).append('\n')
    append("dal ").append(a.dalEpoch).append('\n')
    for (m in a.letti) append("L ").append(m).append('\n')
    for (m in a.seguiti) append("S ").append(m).append('\n')
}

/** null se il testo non e' un'attesa di NeReO: meglio nessuna attesa che una sbagliata. */
fun leggiAttesa(testo: String): Attesa? {
    val righe = testo.split('\n').map { it.trimEnd('\r') }
    if (righe.firstOrNull() != INTESTAZIONE) return null
    val dal = righe.getOrNull(1)?.removePrefix("dal ")?.toLongOrNull() ?: return null
    val letti = HashSet<String>()
    val seguiti = HashSet<String>()
    for (r in righe.drop(2)) {
        when {
            r.startsWith("L ") -> r.substring(2).takeIf { it.isNotBlank() }?.let { letti.add(it) }
            r.startsWith("S ") -> r.substring(2).takeIf { it.isNotBlank() }?.let { seguiti.add(it) }
        }
    }
    return Attesa(letti, seguiti, dal)
}

/**
 * Il file dell'attesa, nella cartella privata dell'app. Caricato una volta e
 * tenuto in memoria: all'arrivo di ogni lotto costa una ricerca in un insieme.
 */
object AttesaRipristino {
    private const val NOME = "attesa_ripristino.txt"
    private var file: File? = null
    private var cache: Attesa? = null
    private var caricata = false

    @Synchronized
    fun init(cartella: File) {
        file = File(cartella, NOME)
        cache = null
        caricata = false
    }

    private fun ora() = System.currentTimeMillis() / 1000

    @Synchronized
    fun corrente(oraEpoch: Long = ora()): Attesa? {
        if (!caricata) {
            cache = file?.takeIf { it.exists() }?.let { f -> runCatching { leggiAttesa(f.readText()) }.getOrNull() }
            caricata = true
        }
        val a = cache ?: return null
        if (a.vuota || attesaScaduta(a, oraEpoch)) {
            svuota()
            return null
        }
        return a
    }

    @Synchronized
    fun aggiungi(letti: Collection<String>, seguiti: Collection<String>, oraEpoch: Long = ora()) {
        if (letti.isEmpty() && seguiti.isEmpty()) return
        val nuova = unisciAttesa(corrente(oraEpoch), letti, seguiti, oraEpoch)
        val f = file
        if (f != null) {
            runCatching {
                val tmp = File(f.parentFile, "$NOME.tmp")
                tmp.writeText(scriviAttesa(nuova))
                if (f.exists()) f.delete()
                tmp.renameTo(f)
            }
        }
        cache = nuova
        caricata = true
    }

    @Synchronized
    fun svuota() {
        runCatching { file?.takeIf { it.exists() }?.delete() }
        cache = null
        caricata = true
    }

    fun applica(articoli: List<Article>): List<Article> =
        if (articoli.isEmpty()) articoli else corrente()?.let { applicaAttesa(articoli, it) } ?: articoli
}
