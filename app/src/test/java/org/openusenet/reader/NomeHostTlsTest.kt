/*
 * OpenUsenet — Copyright (C) 2026 OpenUsenet contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 1.7 / 199 — il controllo del nome host dopo l'handshake TLS.
 *
 * Dalla 1.4 alla 1.6.7 il nome host non veniva controllato su Android (il
 * TrustManager di NeReO e' un X509TrustManager semplice, e Conscrypt fa il
 * controllo di endpointIdentificationAlgorithm solo nella variante con il
 * socket). Provato da Marco il 9/12/2026 con l'IP di eternal-september.
 * L'handshake vero non si puo' provare qui; si provano i pezzi e la struttura.
 */
package org.openusenet.reader

import java.io.File
import java.lang.reflect.Proxy
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.openusenet.reader.nntp.EsitoFiducia
import org.openusenet.reader.nntp.EsitoTls
import org.openusenet.reader.nntp.IdentitaTls
import org.openusenet.reader.nntp.classificaErroreTls
import org.openusenet.reader.nntp.controllaNomeHost
import org.openusenet.reader.nntp.identitaConNomeHost
import org.openusenet.reader.nntp.spiegazioneErroreTls

class NomeHostTlsTest {

    /** Una sessione finta: il verificatore dei test non la guarda. */
    private val sessione: SSLSession = Proxy.newProxyInstance(
        SSLSession::class.java.classLoader,
        arrayOf(SSLSession::class.java),
    ) { _, _, _ -> null } as SSLSession

    private val accetta = HostnameVerifier { _, _ -> true }
    private val rifiuta = HostnameVerifier { _, _ -> false }

    private fun identita(esito: EsitoFiducia) = IdentitaTls(
        spkiSha256 = "spki",
        certificatoSha256 = "cert",
        subject = "CN=nntp.eternal-september.org",
        issuer = "CN=YE1, O=Let's Encrypt, C=US",
        notBefore = 0L,
        notAfter = 1L,
        esito = esito,
    )

    @Test
    fun `nome che corrisponde - nessuna eccezione`() {
        controllaNomeHost("news.eternal-september.org", sessione, accetta)
    }

    @Test
    fun `nome che non corrisponde - il caso di Marco con l'IP`() {
        try {
            controllaNomeHost("157.180.91.226", sessione, rifiuta)
            fail("doveva rifiutare")
        } catch (e: SSLPeerUnverifiedException) {
            // classificato come NOME HOST, non come catena: l'utente legge il
            // messaggio che indica l'interruttore giusto
            assertEquals(EsitoTls.NOME_HOST, classificaErroreTls(e))
            val testo = spiegazioneErroreTls("157.180.91.226", e)
            assertTrue(testo.contains("not issued for this address"))
            assertTrue(testo.contains("157.180.91.226"))
        }
    }

    @Test
    fun `il verificatore riceve proprio l'host del server`() {
        var visto: String? = null
        controllaNomeHost("news.example.org", sessione) { h, _ -> visto = h; true }
        assertEquals("news.example.org", visto)
    }

    @Test
    fun `nome rifiutato - l'identita' diventa NOME_HOST e quindi PENDING, non VALIDA`() {
        val corretta = identitaConNomeHost(identita(EsitoFiducia.OK), nomeHostRifiutato = true)
        assertEquals(EsitoFiducia.NOME_HOST, corretta?.esito)
    }

    @Test
    fun `nome accettato - l'identita' resta com'e'`() {
        val ident = identita(EsitoFiducia.OK)
        assertSame(ident, identitaConNomeHost(ident, nomeHostRifiutato = false))
    }

    @Test
    fun `catena gia' rifiutata - l'esito della catena non si sovrascrive`() {
        val ident = identita(EsitoFiducia.CATENA)
        assertSame(ident, identitaConNomeHost(ident, nomeHostRifiutato = true))
        val scaduto = identita(EsitoFiducia.SOLO_SCADUTO)
        assertSame(scaduto, identitaConNomeHost(scaduto, nomeHostRifiutato = true))
    }

    @Test
    fun `nessuna identita' osservata - resta null`() {
        assertNull(identitaConNomeHost(null, nomeHostRifiutato = true))
    }

    /**
     * Guardia di struttura: il TLS si apre in UN solo punto e li' si controlla il
     * nome. Se qualcuno riscrive un secondo createSocket (com'era fino alla
     * 1.6.7, uno per connect e uno per STARTTLS), questo test lo dice.
     */
    @Test
    fun `NntpClient apre il TLS in un solo punto, con il controllo del nome`() {
        val sorgente = File("src/main/java/org/openusenet/reader/nntp/NntpClient.kt").readText()
        assertEquals(1, Regex("""\.createSocket\(""").findAll(sorgente).count())
        assertEquals(2, Regex("""apriTls\((plainOk|plain)\)""").findAll(sorgente).count())
        assertTrue(sorgente.contains("controllaNomeHost(host, tls.session, HttpsURLConnection.getDefaultHostnameVerifier())"))
    }
}
