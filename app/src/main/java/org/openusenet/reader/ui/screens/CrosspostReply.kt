/*
 * Risposta ai crosspost (beta17 — richiesta Bingo3331, design deciso da Marco).
 *
 * Quando si risponde a un messaggio crospostato su più gruppi, l'utente può
 * scegliere in QUALI gruppi far uscire la risposta:
 *  - default: solo il gruppo corrente (mantiene la linea "niente crosspost per
 *    distrazione");
 *  - opzione: aggiungere altri gruppi dell'originale, fino a un massimo di 3
 *    TOTALI (cap deciso da Marco);
 *  - il testo NON viene mai cancellato: oltre il cap la spunta semplicemente non
 *    risponde più (il "pressostato ferma la pompa, non svuota il serbatoio").
 *
 * Questo file contiene: l'estrazione dei gruppi dall'header `Newsgroups:` e il
 * dialog-selettore condiviso fra ComposeScreen (a pagine) e ComposePane (a
 * pannelli), così la UI è in un solo punto di manutenzione.
 */
package org.openusenet.reader.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.openusenet.reader.AppSettings
import org.openusenet.reader.R
import org.openusenet.reader.data.CROSSPOST_MAX_DI_SERIE
import org.openusenet.reader.data.CROSSPOST_MAX_ESTESO
import org.openusenet.reader.data.CROSSPOST_SENZA_FOLLOWUP
import org.openusenet.reader.data.GERARCHIE_ITALIANE_TESTO
import org.openusenet.reader.data.Group
import org.openusenet.reader.data.Identity
import org.openusenet.reader.data.NewsRepository
import org.openusenet.reader.data.ProblemaCrosspost
import org.openusenet.reader.data.eGruppoItaliano
import org.openusenet.reader.data.massimoCrosspost
import org.openusenet.reader.data.postoNelCrosspost

// NB: `crosspostGroups(headersRaw)` è già definita in ThreadFlatten.kt (stesso
// package org.openusenet.reader.ui.screens) — la riuso, non la ridefinisco.

/**
 * 1.6.1 / 187 (Dave Royal) — IL MESSAGGIO NON E' DI QUESTO GRUPPO?
 *
 * «Ricostruisci discussione» porta nel gruppo anche i padri pubblicati altrove:
 * Dave, in alt.comp.software.thunderbird, ne aveva di alt.comp.windows-10, e
 * rispondendo la risposta usciva in Thunderbird, dove l'autore non la vede.
 * Vale per qualunque articolo la cui riga `Newsgroups:` non contenga il gruppo.
 *
 * Restituisce i gruppi del messaggio se [corrente] non e' fra quelli, altrimenti
 * vuoto. Vuoto anche se uno dei due non si conosce ancora: `headersRaw` arriva
 * col corpo e il nome del gruppo si legge dopo, e nel dubbio non si avvisa.
 * Maiuscole e spazi non contano, come in `altriGruppiCrosspost`.
 */
fun gruppiAltrove(gruppi: List<String>, corrente: String): List<String> {
    val c = corrente.trim()
    val puliti = gruppi.map { it.trim() }.filter { it.isNotEmpty() }
    if (c.isEmpty() || puliti.any { it.equals(c, ignoreCase = true) }) return emptyList()
    return puliti
}

/**
 * Il pulsante dei gruppi in scrittura si mostra? Oltre ai casi di sempre, anche
 * quando l'originale sta altrove: li' i gruppi offerti sono uno solo, e l'avviso
 * rimanderebbe a un pulsante che non c'e' (la QUARTA volta per questa forma, vedi
 * il commento in ComposeScreen). Con un Followup-To a dei gruppi decide lui, come oggi.
 */
fun selettoreDisponibile(
    destinazioneAutore: DestinazioneRisposta,
    gruppiOriginale: List<String>,
    corrente: String,
    /** 1.7.4 / 206: i gruppi che si possono aggiungere, da [gruppiAggiungibili]. */
    aggiungibili: List<String> = emptyList(),
): Boolean =
    gruppiOffertiNelSelettore(destinazioneAutore, gruppiOriginale).size > 1 ||
        (destinazioneAutore !is DestinazioneRisposta.Gruppi &&
            gruppiAltrove(gruppiOriginale, corrente).isNotEmpty()) ||
        aggiungibili.isNotEmpty()

/**
 * 1.7.4 / 206 (Diedrich Ehlerding, 21/12) — PORTARE LA DISCUSSIONE ALTROVE.
 *
 * Rispondendo, il selettore offriva solo i gruppi dell'originale (e quelli del
 * suo Followup-To). Chi vuole spostare una discussione fuori tema scrive
 * «misc.bla,misc.blabla» con Followup-To misc.blabla, e misc.blabla
 * nell'originale non c'e'. Qui i gruppi sottoscritti dello STESSO server del
 * gruppo [gruppoCorrenteId] (la risposta parte da li': un gruppo di un altro
 * server potrebbe non esistere su questo), tolti quelli gia' offerti
 * ([giaOfferti], maiuscole e spazi non contano), in ordine alfabetico. Vuoto se
 * il gruppo corrente non e' fra i sottoscritti: senza il suo server non si sa
 * cosa offrire, e nel dubbio non si offre niente.
 *
 * Una volta aggiunto, il gruppo entra nei Newsgroups, e il Followup-To della
 * 1.7.3 lo propone da solo: e' fra i gruppi del messaggio.
 */
fun gruppiAggiungibili(
    sottoscritti: List<Group>,
    gruppoCorrenteId: Long?,
    giaOfferti: List<String>,
): List<String> {
    val corrente = sottoscritti.firstOrNull { it.id == gruppoCorrenteId } ?: return emptyList()
    val esclusi = giaOfferti.map { it.trim().lowercase() }.toSet()
    return sottoscritti.asSequence()
        .filter { it.serverId == corrente.serverId }
        .map { it.name.trim() }
        .filter { it.isNotEmpty() && it.lowercase() !in esclusi }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }
        .toList()
}

/**
 * I gruppi da segnalare scrivendo: quelli dell'originale che la risposta non
 * raggiunge. Vuoto con un Followup-To a dei gruppi, che ha il suo avviso, e
 * appena l'utente li ha aggiunti: l'avviso non deve smentire la riga dei gruppi.
 */
fun gruppiDaSegnalare(
    gruppiOriginale: List<String>,
    corrente: String,
    destinazioneAutore: DestinazioneRisposta,
    destinazioni: List<String>,
): List<String> =
    if (destinazioneAutore is DestinazioneRisposta.Gruppi) emptyList()
    else gruppiAltrove(gruppiOriginale, corrente)
        .filter { g -> destinazioni.none { it.equals(g, ignoreCase = true) } }

/**
 * La riga rossa sui gruppi di un messaggio, nelle tre viste di lettura (prima
 * erano tre copie). «Pubblicato in» prende il posto del crosspost: due righe coi
 * gruppi stessi direbbero la stessa cosa. [soloNomi]: la vista continua, dove
 * Dave vuole i soli gruppi (1.2.5), non per «Pubblicato in», che da solo non si
 * distinguerebbe da un crosspost.
 */
@Composable
fun RigaGruppiMessaggio(
    headersRaw: String?,
    gruppoCorrente: String,
    modifier: Modifier = Modifier,
    soloNomi: Boolean = false,
) {
    // 1.7.5 / 207: il Followup-To dell'autore si vede gia' leggendo, nelle tre viste.
    Column(modifier) {
        RigaPubblicatoIn(headersRaw, gruppoCorrente, soloNomi)
        RigaFollowupInLettura(headersRaw)
    }
}

@Composable
private fun RigaFollowupInLettura(headersRaw: String?) {
    val testo = when (val d = remember(headersRaw) { followupDaMostrare(headersRaw) }) {
        is DestinazioneRisposta.Nessuna -> return
        is DestinazioneRisposta.SoloAutore -> stringResource(R.string.art_followup_poster)
        is DestinazioneRisposta.Gruppi -> stringResource(R.string.art_followup_gruppi, d.gruppi.joinToString(", "))
    }
    Text(testo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun RigaPubblicatoIn(headersRaw: String?, gruppoCorrente: String, soloNomi: Boolean) {
    val gruppi = remember(headersRaw) { crosspostGroups(headersRaw) }
    val altrove = gruppiAltrove(gruppi, gruppoCorrente)
    val testo = when {
        altrove.isNotEmpty() -> stringResource(R.string.art_pubblicato_in, altrove.joinToString(", "))
        gruppi.size < 2 -> return
        soloNomi -> gruppi.joinToString(", ")
        else -> stringResource(R.string.art_crossposted, gruppi.size, gruppi.joinToString(", "))
    }
    Text(
        testo,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

/** L'avviso in scrittura, nelle due viste. [gruppi]: vedi [gruppiDaSegnalare]. */
@Composable
fun AvvisoPubblicatoAltrove(gruppi: List<String>, destinazioni: List<String>) {
    if (gruppi.isEmpty()) return
    Text(
        stringResource(
            R.string.cmp_pubblicato_altrove,
            gruppi.joinToString(", "),
            destinazioni.joinToString(", "),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/**
 * I gruppi su cui questo messaggio uscirà davvero: il gruppo corrente più gli
 * extra scelti, senza vuoti e senza ripetizioni, nell'ordine in cui compariranno
 * nell'intestazione `Newsgroups:`.
 *
 * NASCE DA UNA SEGNALAZIONE DI DAVE ROYAL (17 settembre 2026):
 *   «When replying to multiple groups, the compose window only shows the group I
 *    am reading. […] this makes me think it's only going to one group or wonder
 *    whether I specified the groups correctly.»
 *
 * Fino alla 1.3.7 la schermata di scrittura mostrava `Gruppo: <uno>` — al
 * singolare, il solo gruppo che si stava leggendo — mentre la risposta poteva
 * uscire su tre. Non è un difetto estetico: riguarda **ciò che NeReO mette sulla
 * rete**, ed è la stessa categoria per cui la 1.3.6 è uscita prima della 1.4.
 * Quello che finisce negli archivi altrui non si corregge dopo.
 *
 * Funzione PURA e provata in `CoreTests`, non logica dentro una @Composable:
 * i punti che la usano sono due (vista a pagine e vista a pannelli), ed è
 * esattamente la soglia oltre la quale questo progetto estrae invece di
 * copiare.
 *
 * `LinkedHashSet`: toglie i duplicati SENZA riordinare. Il gruppo corrente resta
 * primo — è quello in cui si sta leggendo, e per convenzione Usenet è il
 * riferimento della risposta.
 */
fun gruppiDestinazione(corrente: String, extra: List<String>): List<String> {
    val out = LinkedHashSet<String>()
    if (corrente.isNotBlank()) out.add(corrente.trim())
    for (g in extra) if (g.isNotBlank()) out.add(g.trim())
    return out.toList()
}

/**
 * 1.7.5 / 207: perche' Invia e' spento, nelle due schermate di scrittura. La
 * regola e' [org.openusenet.reader.data.problemaCrosspost], la stessa dell'invio.
 */
@Composable
fun AvvisoLimiteCrosspost(problema: ProblemaCrosspost?, gruppi: List<String>) {
    val massimo = massimoCrosspost(gruppi, AppSettings.crosspostEsteso)
    val testo = when (problema) {
        null -> return
        ProblemaCrosspost.TROPPI_GRUPPI ->
            stringResource(R.string.xp_troppi_gruppi, gruppi.size, massimo) + " " + percheIlMassimo(gruppi)
        ProblemaCrosspost.SERVE_FOLLOWUP ->
            stringResource(R.string.xp_serve_followup, CROSSPOST_SENZA_FOLLOWUP)
    }
    Text(
        testo,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/**
 * 1.7.6 / 208: PERCHE' il massimo e' quello, detto dove ci si sbatte contro. Con un
 * gruppo italiano spiega il 3; senza, dice che il 6 si puo' attivare e dove.
 * Vuoto quando il 6 e' gia' in vigore: non c'e' niente da spiegare.
 */
@Composable
private fun percheIlMassimo(gruppi: Collection<String>): String = when {
    gruppi.any(::eGruppoItaliano) ->
        stringResource(R.string.xp_perche_tre, GERARCHIE_ITALIANE_TESTO, CROSSPOST_MAX_DI_SERIE)
    !AppSettings.crosspostEsteso ->
        stringResource(R.string.xp_come_sei, CROSSPOST_MAX_ESTESO)
    else -> ""
}

/**
 * Le note in fondo ai due selettori, in un posto solo. [scelti] = tutti i gruppi
 * del messaggio, corrente compreso; [offerti] = quelli che il selettore mostra.
 */
@Composable
private fun NoteLimiteCrosspost(scelti: List<String>, offerti: List<String>) {
    val esteso = AppSettings.crosspostEsteso
    val massimo = massimoCrosspost(scelti, esteso)
    // Dal quarto gruppo si dice subito che servira' il Followup-To.
    if (scelti.size in (CROSSPOST_SENZA_FOLLOWUP + 1)..massimo) {
        AvvisoLimiteCrosspost(ProblemaCrosspost.SERVE_FOLLOWUP, scelti)
    }
    // Un Followup-To dell'autore puo' partire gia' oltre il massimo.
    if (scelti.size > massimo) {
        AvvisoLimiteCrosspost(ProblemaCrosspost.TROPPI_GRUPPI, scelti)
        return
    }
    val pieno = scelti.size == massimo
    // Con tre o piu' gruppi esteri il 6 e' in vigore, ma quelli italiani si
    // spengono: senza una riga sembrerebbe un difetto.
    val italianiSpenti = offerti.filter { it !in scelti && eGruppoItaliano(it) }
        .filterNot { postoNelCrosspost(it, scelti, esteso) }
    val righe = buildList {
        if (pieno) {
            add(stringResource(R.string.xp_max_reached, massimo))
            add(percheIlMassimo(scelti))
        }
        if (massimo == CROSSPOST_MAX_ESTESO && italianiSpenti.isNotEmpty()) {
            add(percheIlMassimo(italianiSpenti))
        }
    }.filter { it.isNotEmpty() }
    if (righe.isNotEmpty()) {
        Text(
            righe.joinToString(" "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * L'etichetta che dice DOVE uscira' il messaggio, in un posto solo.
 *
 * 1.4.6 - §A13.1, dalle prove 9A di Dave Royal del 29 settembre 2026. Le due
 * viste avevano ognuna la sua copia di questa scelta, e TUTTE E DUE, con un
 * `Followup-To` a un solo gruppo, mostravano il gruppo che si stava LEGGENDO
 * invece di quello in cui il messaggio sarebbe uscito: si leggeva
 * «Group: it.test» una riga sopra l'avviso che diceva uk.test.
 *
 * NON ERA UNA SVISTA, ed e' la lezione che vale oltre il caso. Fino alla 1.4
 * `destinazioni` con un elemento solo ERA SEMPRE il gruppo di lettura: i due
 * valori erano interscambiabili, e usare il secondo era comodo e innocuo. Il
 * `Followup-To` li ha fatti divergere, e da quel momento ogni punto che usava
 * il secondo per comodita' e' diventato un difetto - continuando a funzionare
 * in tutti i casi tranne quello nuovo, quindi senza annunciarsi.
 *
 * Estratta invece di corretta due volte: era un termine in due posti, e il
 * principio 2 del quaderno dice di estrarre prima di aggiungere la N-esima
 * copia. Il ripiego «…» copre il caso - in pratica irraggiungibile - di una
 * lista vuota: `gruppiDestinazione` restituisce vuoto solo se il gruppo
 * corrente e' in bianco e non ci sono extra. Il segnaposto tipografico e'
 * uguale in tutte le lingue, quindi non serve una risorsa: la nota arriva da
 * qui dalla `displayedGroupName` dei pannelli, sparita con l'estrazione -
 * quando si estrae un componente si porta via anche il suo contenitore.
 */
@Composable
fun etichettaDestinazioni(destinazioni: List<String>): String =
    if (destinazioni.size > 1) {
        stringResource(R.string.cmp_groups, destinazioni.joinToString(", "))
    } else {
        stringResource(
            R.string.cmp_group,
            destinazioni.firstOrNull()?.takeIf { it.isNotBlank() } ?: "…",
        )
    }

/**
 * 1.6 (Dave Royal) — il nome dell'identità da mostrare in scrittura, o null se
 * non va mostrata: con una sola identità non c'è niente da distinguere, e se
 * nome o indirizzo sono stati cambiati a mano (o vengono da una bozza) la riga
 * direbbe il falso. Il confronto sull'indirizzo ignora le maiuscole, come
 * [AppSettings.eMioPost].
 */
fun etichettaIdentita(
    nickname: String,
    nome: String,
    email: String,
    quanteIdentita: Int,
    fromName: String,
    fromEmail: String,
): String? {
    if (quanteIdentita < 2 || nickname.isBlank()) return null
    if (nome != fromName.trim() || !email.equals(fromEmail.trim(), ignoreCase = true)) return null
    return nickname
}

/** La riga «Identità: X» sopra il messaggio, nelle due viste. Vedi [etichettaIdentita]. */
@Composable
fun RigaIdentita(repo: NewsRepository, identita: Identity?, fromName: String, fromEmail: String) {
    val tutte by repo.identities.collectAsState(initial = emptyList())
    val i = identita ?: return
    val nick = etichettaIdentita(i.nickname, i.name, i.email, tutte.size, fromName, fromEmail) ?: return
    Text(
        stringResource(R.string.cmp_identity, nick),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/**
 * I gruppi EXTRA con cui una risposta a un crosspost deve NASCERE, prima che
 * l'utente scelga qualcosa.
 *
 * PERCHE' ESISTE, ED E' LA CORREZIONE DI §A10 (1.4.5).
 * L'impostazione «rispondi sempre a tutti i gruppi» esiste dalla 1.2.7 (Dave
 * #8), ma era consultata in UN SOLO POSTO: l'inizializzazione di
 * [CrosspostReplyDialog]. Nella vista a PANNELLI quel dialogo si apre sempre
 * prima della scrittura, quindi l'impostazione veniva onorata. Nella vista a
 * PAGINE, dalla beta17, si va dritti in scrittura — il dialogo c'e' ma si apre
 * solo se lo chiedi — e `extraGroups` nasceva vuoto: l'impostazione, pur
 * accesa, non aveva alcun effetto.
 *
 * Dave Royal, 19 settembre: *«with reply-to-all-groups on, replying to a
 * crosspost in phone mode the compose screen shows only the group I was
 * reading»*. Aveva ragione, e la voce delle note della 1.4 — «rispondendo a un
 * crosspost ora si vede dove il messaggio andra' davvero» — era vera **solo a
 * pannelli**.
 *
 * NON E' UNA COPIA DI LOGICA IN PIU', E' QUELLA DI PRIMA MESSA IN COMUNE: il
 * dialogo e la schermata di scrittura chiamano questa.
 *
 * [tuttiIGruppi] e' un parametro e non una lettura diretta di `AppSettings`
 * apposta: cosi' la funzione e' pura e sta in `CoreTests` come
 * [gruppiDestinazione].
 *
 * 1.6.1 / 187 (Dave Royal): se il gruppo corrente non e' fra quelli dell'originale
 * non e' un crosspost, e niente si aggiunge da solo. Al telefono la risposta
 * usciva anche nel gruppo d'origine senza che nessuno lo avesse scelto, nei
 * pannelli no. Decide l'utente, dal selettore.
 */
fun extraPredefinitiCrosspost(
    allGroups: List<String>,
    currentGroup: String,
    tuttiIGruppi: Boolean,
): List<String> =
    if (!tuttiIGruppi || gruppiAltrove(allGroups, currentGroup).isNotEmpty()) emptyList()
    else allGroups.filter { it != currentGroup && it.isNotBlank() }
        .take(CROSSPOST_SENZA_FOLLOWUP - 1)

/*
 * ====================================================================
 * 1.4.6 (§A1, piano C) — IL SELETTORE SMETTE DI IGNORARE L'AUTORE
 * ====================================================================
 *
 * IL DIFETTO, Dave Royal, prova 9B del 29 settembre: *«the group selector does
 * not give the option of uk.test only»*. Un messaggio crospostato in `it.test` e
 * `uk.test` con `Followup-To: uk.test` va risposto su `uk.test` E BASTA — ma il
 * selettore era costruito sui `Newsgroups:` dell'ORIGINALE e teneva il gruppo di
 * lettura spuntato e non deselezionabile. La destinazione giusta non era
 * esprimibile.
 *
 * E il difetto gemello (A1, 22 settembre): siccome aprire il selettore impostava
 * `crosspostScelto`, il solo GESTO DI CONTROLLO buttava via il Followup-To. Non
 * era «l'utente ha deciso»: era «l'utente non aveva modo di decidere quello».
 *
 * LA CORREZIONE, e la sua forma conta. Non si tocca il contratto del dialogo —
 * resta «un gruppo obbligatorio piu' gli extra scelti» — si cambia COSA gli si
 * passa. Quando l'autore ha chiesto dei gruppi, il gruppo obbligatorio e' il
 * PRIMO DI QUELLI, e l'elenco offerto e' l'unione fra la sua richiesta e i
 * gruppi dell'originale.
 *
 * Cosi' «uk.test soltanto» si ottiene confermando senza extra, «tutti e due»
 * spuntando `it.test`, e aprire il selettore per guardare non distrugge piu'
 * niente.
 *
 * ⚠️ LA PROPRIETA' CHE RENDE SICURA QUESTA MODIFICA: tutte e due le funzioni qui
 * sotto sono l'IDENTITA' sul caso senza `Followup-To`. Un messaggio normale
 * passa esattamente per i valori di prima, byte per byte. La non-regressione non
 * e' una speranza da collaudare: e' una proprieta' da leggere.
 *
 * ⚠️ COSA QUESTA CORREZIONE NON FA, detto qui perche' non si creda coperto.
 * Non esiste un modo esplicito di IGNORARE la richiesta dell'autore: con un
 * `Followup-To: uk.test` non si puo' rispondere su `it.test` soltanto. Dave
 * aveva proposto un riquadro «Follow-ups requested to…. Accept or ignore?» al
 * tocco su «rispondi»; quel riquadro aggiungerebbe un passaggio al caso che lui
 * stesso ha verificato funzionare, quindi la decisione sul FLUSSO resta sua e
 * non e' stata presa qui. Questa correzione fa le tre cose che servono a
 * qualunque flusso lui scelga, e non ne inventa uno.
 */

/**
 * Il gruppo in cui la risposta esce COMUNQUE: quello che il selettore tiene
 * spuntato e non deselezionabile.
 *
 * Senza `Followup-To` e' il gruppo che si sta leggendo, come e' sempre stato.
 * Con un `Followup-To` a dei gruppi e' il PRIMO di quelli — perche' una risposta
 * deve pur uscire da qualche parte, e il posto che l'autore ha indicato e' una
 * scelta piu' difendibile del gruppo in cui ci si trova per caso.
 *
 * ⚠️ Si legge la destinazione GREZZA, non quella «ancora in vigore». E' voluto:
 * dopo una conferma nel selettore la richiesta dell'autore si ritira (vedi
 * [destinazioneAncoraInVigore]), ma l'ancora della scelta che l'utente ha appena
 * fatto resta quella. Leggere il valore ritirato farebbe tornare il gruppo di
 * lettura un istante dopo la conferma — cioe' il difetto A1 da capo.
 */
/** I gruppi che l'autore ha chiesto, oppure vuoto. Un solo punto che scarta l'involucro. */
fun gruppiChiestiDallAutore(destinazione: DestinazioneRisposta): List<String> =
    (destinazione as? DestinazioneRisposta.Gruppi)?.gruppi?.map { it.trim() }?.filter { it.isNotEmpty() }
        .orEmpty()

/**
 * 1.4.6 (par. A1) — LA SELEZIONE DI PARTENZA QUANDO L'AUTORE HA CHIESTO QUALCOSA.
 *
 * ⚠️ IL DIFETTO CHE CHIUDE, trovato da Marco il 1 ottobre 2026 su uno screenshot
 * del dialogo. Con «rispondi sempre a tutti i gruppi» attivo (l'impostazione di
 * Dave, 1.2.7) il selettore partiva con TUTTI gli altri gruppi spuntati. Da
 * quando l'elenco offerto e' l'unione fra la richiesta dell'autore e i gruppi
 * dell'originale, «tutti gli altri» ha cominciato a comprendere anche quelli che
 * l'autore aveva ESCLUSO: su un Followup-To a `uk.test`, il dialogo nasceva con
 * `it.test` gia' spuntato e confermando la risposta usciva su DUE gruppi.
 *
 * Avevo corretto una degradazione del Followup-To e ne avevo aperta un'altra
 * dalla porta accanto.
 *
 * LA REGOLA, e non e' un caso particolare: «tutti i gruppi» e' una preferenza su
 * COME trattare un crosspost, e un `Followup-To` non e' un crosspost — e' una
 * destinazione nominata. Una preferenza generica non raffina una richiesta
 * esplicita: la contraddice. Quando l'autore ha nominato dei gruppi, la
 * selezione di partenza e' la SUA, e l'impostazione resta per i crosspost veri.
 *
 * Identita' sul caso di tutti i giorni: senza `Followup-To` chiama esattamente
 * [extraPredefinitiCrosspost] come prima.
 */
fun extraPredefinitiRisposta(
    allGroups: List<String>,
    currentGroup: String,
    gruppiAutore: List<String>,
    tuttiIGruppi: Boolean,
): List<String> =
    if (gruppiAutore.isNotEmpty()) gruppiAutore.filter { it != currentGroup && it.isNotBlank() }
    else extraPredefinitiCrosspost(allGroups, currentGroup, tuttiIGruppi)

fun gruppoObbligatorio(gruppoDiLettura: String, destinazioneAutore: DestinazioneRisposta): String =
    gruppiChiestiDallAutore(destinazioneAutore).firstOrNull() ?: gruppoDiLettura

/**
 * I gruppi che il selettore mette in elenco: la richiesta dell'autore PRIMA,
 * poi quelli dell'originale, senza ripetizioni.
 *
 * L'ordine non e' estetico: il primo e' quello obbligatorio, e deve essere lo
 * stesso che restituisce [gruppoObbligatorio].
 *
 * Qui cade anche il limite «solo gruppi sottoscritti». Dave lo accetta per
 * SCRIVERE un `Followup-To` (li' i gruppi li sceglie lui e puo' sottoscriverli),
 * non per RISPETTARNE uno: *«theoretically none of the groups being replied to
 * will be subscribed to»* — li ha scelti qualcun altro.
 */
fun gruppiOffertiNelSelettore(
    destinazioneAutore: DestinazioneRisposta,
    gruppiOriginale: List<String>,
): List<String> {
    val out = LinkedHashSet<String>()
    out.addAll(gruppiChiestiDallAutore(destinazioneAutore))
    for (g in gruppiOriginale) if (g.isNotBlank()) out.add(g.trim())
    return out.toList()
}

/**
 * Dialog che avvisa del crosspost e lascia scegliere i gruppi di risposta.
 * [currentGroup] è pre-selezionato e NON deselezionabile (la risposta esce
 * sempre almeno lì). Alla conferma richiama [onConfirm] con i gruppi EXTRA
 * scelti (escluso quello obbligatorio), già limitati al cap.
 *
 * ⚠️ 1.4.6 (§A1): [currentGroup] NON è più per forza il gruppo che si sta
 * leggendo, e [allGroups] non è più per forza la riga `Newsgroups:`
 * dell'originale. Con un `Followup-To` sono [gruppoObbligatorio] e
 * [gruppiOffertiNelSelettore], cioè la richiesta dell'autore. *Il dialogo non se
 * ne accorge e non deve: il suo contratto è «un gruppo fisso più degli extra», e
 * quale sia il gruppo fisso è una decisione di chi lo apre.* È il motivo per cui
 * questa correzione non ha toccato nessuno dei quattro punti di chiamata più del
 * necessario.
 */
@Composable
fun CrosspostReplyDialog(
    currentGroup: String,
    allGroups: List<String>,
    /**
     * 1.4 (Dave Royal) — la scelta GIÀ fatta in questa composizione, oppure
     * `null` se non è ancora stata fatta. Vedi la nota sotto: la differenza fra
     * «non ho ancora scelto» e «ho scelto di non aggiungere niente» non si può
     * rappresentare con una lista vuota, e confonderle è il difetto.
     */
    giaScelti: List<String>? = null,
    /**
     * 1.4.6 (par. A1): i gruppi che l'AUTORE ha chiesto, vuoto se non ne ha
     * chiesti. Vuoto = il dialogo si comporta e si legge esattamente come prima,
     * parola per parola. Non vuoto cambia quattro cose, e tutte perche'
     * altrimenti direbbe il falso: la selezione di partenza (quella dell'autore,
     * non «tutti i gruppi»), il titolo, e le due frasi che parlano di «questo
     * gruppo» — che, con un Followup-To, questo gruppo non e'.
     */
    gruppiAutore: List<String> = emptyList(),
    /**
     * 1.7.4 / 206 (Diedrich Ehlerding): gruppi che non sono nell'originale e si
     * possono aggiungere ([gruppiAggiungibili]). Vuoto = il dialogo e' quello di
     * prima: lo passano solo le due schermate di scrittura, non gli avvisi del
     * crosspost nei pannelli di lettura.
     */
    aggiungibili: List<String> = emptyList(),
    onConfirm: (extraGroups: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val altri = remember(allGroups, currentGroup) { allGroups.filter { it != currentGroup } }
    // 1.7.4 / 206: un messaggio in un solo gruppo, senza Followup-To e non
    // altrove. Prima qui il dialogo non si apriva; ora si apre per aggiungere, e
    // «Messaggio crosspostato» sarebbe falso.
    val soloAggiunta = allGroups.size <= 1 && gruppiAutore.isEmpty() &&
        gruppiAltrove(allGroups, currentGroup).isEmpty()
    var query by remember { mutableStateOf("") }
    val aggiungibiliFiltrati = remember(aggiungibili, query) {
        if (query.isBlank()) aggiungibili
        else aggiungibili.filter { it.contains(query.trim(), ignoreCase = true) }
    }
    // 1.6.1 / 187 (Dave Royal): l'originale sta altrove. «Messaggio crosspostato»
    // e «pubblicato in 1 gruppi» sarebbero falsi.
    val altrove = remember(allGroups, currentGroup) { gruppiAltrove(allGroups, currentGroup) }
    /*
     * 1.2.7 (Dave #8): con "rispondi sempre a tutti i gruppi" attivo, la
     * selezione parte già con gli altri gruppi spuntati (fino al cap: corrente +
     * extra). Default (flag off): parte solo col gruppo corrente.
     *
     * 1.4 (Dave Royal, 17 settembre 2026) — CONTROLLARE NON DEVE MODIFICARE.
     *
     * Fino alla 1.3.7 questa inizializzazione guardava SOLO l'impostazione, e
     * `extraGroups` non veniva nemmeno passato qui dentro. Conseguenza: chi
     * apriva il dialogo per VERIFICARE di aver tolto due gruppi se li ritrovava
     * rimessi, perché la selezione ripartiva dal default. Le sue parole:
     *   «if I tap the x-post icon to check or change what groups I specified it
     *    reverts to the default - 'all' in my case. It should show what I
     *    actually specified IMO.»
     * Ha ragione, e il caso peggiore è proprio quello innocente: il gesto di
     * controllo distrugge ciò che controlla.
     *
     * Perché `null` e non una lista vuota: «ho scelto di non aggiungere nessun
     * gruppo» e «non ho ancora scelto» sono stati DIVERSI, e con
     * `rispostaCrosspostTuttiIGruppi` attivo portano a due schermate opposte.
     * Una lista vuota li confonderebbe, e il difetto tornerebbe identico sul
     * caso «ho tolto tutti gli extra».
     */
    var selezionati by remember {
        mutableStateOf(
            when {
                giaScelti != null -> giaScelti.toSet()
                // 1.4.5 (§A10): la regola sta in extraPredefinitiCrosspost, qui
                // sotto. Era scritta qui dentro, e il percorso a PAGINE — che
                // questo dialogo non lo apre — non la vedeva affatto.
                else -> extraPredefinitiRisposta(
                    allGroups = allGroups,
                    currentGroup = currentGroup,
                    gruppiAutore = gruppiAutore,
                    tuttiIGruppi = AppSettings.rispostaCrosspostTuttiIGruppi,
                ).toSet()
            },
        )
    }
    // gruppi totali selezionati = corrente (fisso) + extra scelti
    val totale = 1 + selezionati.size
    val scelti = listOf(currentGroup) + selezionati
    val esteso = AppSettings.crosspostEsteso
    val massimo = massimoCrosspost(scelti, esteso)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (gruppiAutore.isEmpty() && altrove.isEmpty() && !soloAggiunta) stringResource(R.string.xp_title)
                // «Messaggio crosspostato» sarebbe falso: il 9A sta su UN gruppo.
                else stringResource(R.string.xp_title_followup),
            )
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    when {
                        gruppiAutore.isNotEmpty() -> stringResource(
                            // allGroups e' l'UNIONE, non i gruppi dell'originale: dire
                            // «pubblicato in N gruppi» conterebbe una cosa per un'altra.
                            R.string.xp_note_followup,
                            gruppiAutore.joinToString(", "), massimo,
                        )
                        altrove.isNotEmpty() -> stringResource(
                            R.string.xp_note_altrove, altrove.joinToString(", "), massimo,
                        )
                        soloAggiunta -> stringResource(R.string.xp_note_add, massimo)
                        else -> stringResource(R.string.xp_note, allGroups.size, massimo)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                // gruppo obbligatorio: sempre attivo, non deselezionabile
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(checked = true, enabled = false, onCheckedChange = null)
                    Text(
                        if (gruppiAutore.isEmpty()) stringResource(R.string.xp_this_group, currentGroup)
                        // Con un Followup-To il gruppo fisso NON e' quello che si
                        // sta leggendo, ed e' il punto di tutta la correzione.
                        else stringResource(R.string.xp_group_autore, currentGroup),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
                // altri gruppi dell'originale: spuntabili fino al cap
                altri.forEach { g ->
                    val checked = g in selezionati
                    // spuntabile se già scelto (per togliere) o se c'è ancora posto
                    val abilitato = checked || postoNelCrosspost(g, scelti, esteso)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = checked,
                                enabled = abilitato,
                                onValueChange = { on ->
                                    selezionati = if (on) selezionati + g else selezionati - g
                                },
                            ),
                    ) {
                        Checkbox(checked = checked, enabled = abilitato, onCheckedChange = null)
                        Text(
                            g,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (abilitato) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        )
                    }
                }
                // 1.7.4 / 206 (Diedrich Ehlerding): gruppi non nell'originale.
                // Stesso tetto e stessa selezione dei gruppi dell'originale: per
                // chi conferma sono tutti «extra», e l'invio non li distingue.
                if (aggiungibili.isNotEmpty()) {
                    Text(
                        stringResource(R.string.xp_add_other),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.xp_search_group)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                    aggiungibiliFiltrati.forEach { g ->
                        val checked = g in selezionati
                        val abilitato = checked || postoNelCrosspost(g, scelti, esteso)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = checked,
                                    enabled = abilitato,
                                    onValueChange = { on ->
                                        selezionati = if (on) selezionati + g else selezionati - g
                                    },
                                ),
                        ) {
                            Checkbox(checked = checked, enabled = abilitato, onCheckedChange = null)
                            Text(
                                g,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (abilitato) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            )
                        }
                    }
                }
                NoteLimiteCrosspost(scelti, altri + aggiungibili)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selezionati.toList()) }) {
                Text(
                    when {
                        selezionati.isNotEmpty() -> stringResource(R.string.xp_reply_n, totale)
                        // «Rispondi solo qui» direbbe il falso: «qui» e' il gruppo
                        // che si legge, e la risposta esce dove ha chiesto l'autore.
                        gruppiAutore.isNotEmpty() ->
                            stringResource(R.string.xp_reply_only_in, currentGroup)
                        else -> stringResource(R.string.xp_reply_here)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/**
 * beta18 (Marco): selettore gruppi extra per un NUOVO thread in crosspost.
 * A differenza di CrosspostReplyDialog (che mostra i gruppi dell'originale),
 * qui l'utente sceglie liberamente tra i propri gruppi sottoscritti.
 * Cap: [massimoCrosspost] in tutto, corrente compreso (stesso cap del crosspost
 * in risposta). "Per evitare il multipost nei due newsgroup" — Bingo3331.
 *
 * [currentGroup] è il gruppo di partenza (già incluso, non toglibile).
 * [subscribedGroups] = nomi dei gruppi sottoscritti (escluso il corrente).
 * [onConfirm] riceve i gruppi EXTRA scelti (escluso il corrente).
 */
@Composable
fun CrosspostNuovoThreadDialog(
    currentGroup: String,
    subscribedGroups: List<String>,
    /** 1.4: come in [CrosspostReplyDialog] — la scelta già fatta, o `null`. */
    giaScelti: List<String>? = null,
    onConfirm: (extraGroups: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val altri = remember(subscribedGroups, currentGroup) {
        subscribedGroups.filter { it != currentGroup }.sorted()
    }
    // 1.4: stesso difetto del dialogo di risposta, stessa correzione. Qui non
    // c'e' un default da impostazione, ma riaprire il selettore azzerava
    // comunque i gruppi gia' scelti per il nuovo messaggio.
    var selezionati by remember { mutableStateOf(giaScelti?.toSet() ?: setOf()) }
    val totale = 1 + selezionati.size
    val scelti = listOf(currentGroup) + selezionati
    val esteso = AppSettings.crosspostEsteso
    val massimo = massimoCrosspost(scelti, esteso)
    // campo di ricerca per trovare gruppi velocemente su liste lunghe
    var query by remember { mutableStateOf("") }
    val filtrati = remember(altri, query) {
        if (query.isBlank()) altri
        else altri.filter { it.contains(query.trim(), ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.xp_new_title)) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
            ) {
                Text(
                    stringResource(R.string.xp_new_note, massimo - 1),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                // gruppo corrente: fisso, non deselezionabile
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(checked = true, enabled = false, onCheckedChange = null)
                    Text(
                        stringResource(R.string.xp_this_group, currentGroup),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
                if (altri.isNotEmpty()) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.xp_search_group)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        filtrati.forEach { g ->
                            val checked = g in selezionati
                            val abilitato = checked || postoNelCrosspost(g, scelti, esteso)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        value = checked,
                                        enabled = abilitato,
                                        onValueChange = { on ->
                                            selezionati = if (on) selezionati + g else selezionati - g
                                        },
                                    ),
                            ) {
                                Checkbox(checked = checked, enabled = abilitato, onCheckedChange = null)
                                Text(
                                    g,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (abilitato) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                )
                            }
                        }
                        NoteLimiteCrosspost(scelti, altri)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selezionati.toList()) }) {
                Text(if (selezionati.isEmpty()) stringResource(R.string.xp_only_here) else stringResource(R.string.xp_send_n, totale))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/**
 * 1.4 — L'AVVISO DEL `Followup-To`, condiviso fra la vista a pagine e quella a
 * pannelli.
 *
 * PERCHE' ESISTE, e perche' NON e' silenzioso.
 * Rispettare il `Followup-To` significa far uscire la risposta in un gruppo
 * DIVERSO da quello che l'utente sta guardando. Farlo senza dirlo sarebbe
 * sostituire una scortesia (ignorare l'header) con una sorpresa (pubblicare
 * dove l'utente non si aspetta). L'avviso e' la meta' della funzione.
 *
 * Condivisa dal primo giorno, non alla terza copia: i punti di uso sono gia'
 * due, ed e' la soglia oltre la quale questo progetto estrae.
 */
@Composable
fun AvvisoFollowupTo(
    destinazione: DestinazioneRisposta,
    gruppoCorrente: String,
    /** Indirizzo dell'autore, per il caso `poster`. null se non riconoscibile. */
    indirizzoAutore: String?,
    onCopiaIndirizzo: (String) -> Unit,
    onApriPosta: (String) -> Unit,
) {
    when (destinazione) {
        is DestinazioneRisposta.Nessuna -> Unit

        is DestinazioneRisposta.Gruppi -> Text(
            stringResource(
                R.string.cmp_followup_gruppi,
                destinazione.gruppi.joinToString(", "),
                gruppoCorrente,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 4.dp),
        )

        is DestinazioneRisposta.SoloAutore -> Column(Modifier.padding(bottom = 4.dp)) {
            Text(
                stringResource(R.string.cmp_followup_poster),
                style = MaterialTheme.typography.bodySmall,
                // error, non primary: qui NON stiamo facendo quello che
                // l'autore ha chiesto, e il colore deve dirlo.
                color = MaterialTheme.colorScheme.error,
            )
            if (indirizzoAutore != null) {
                Text(
                    indirizzoAutore,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row {
                    TextButton(onClick = { onCopiaIndirizzo(indirizzoAutore) }) {
                        Text(stringResource(R.string.common_copy))
                    }
                    TextButton(onClick = { onApriPosta(indirizzoAutore) }) {
                        Text(stringResource(R.string.cmp_followup_apri_posta))
                    }
                }
            }
        }
    }
}

/**
 * Apre l'app di posta del telefono su [indirizzo], per il caso
 * `Followup-To: poster`.
 *
 * `ACTION_SENDTO` con schema `mailto:` — nessun SMTP dentro NeReO, che resta un
 * lettore Usenet: si passa la richiesta a chi la posta la sa mandare. Se sul
 * dispositivo non c'e' nessuna app di posta non succede niente di rumoroso:
 * l'indirizzo resta scritto sopra e copiabile, che e' il ripiego giusto.
 */
fun apriAppDiPosta(ctx: android.content.Context, indirizzo: String) {
    runCatching {
        ctx.startActivity(
            android.content.Intent(
                android.content.Intent.ACTION_SENDTO,
                android.net.Uri.parse("mailto:" + indirizzo),
            ),
        )
    }
}
