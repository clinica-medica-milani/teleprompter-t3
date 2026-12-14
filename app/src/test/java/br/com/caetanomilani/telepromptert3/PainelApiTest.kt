package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.painel.HttpResponse
import br.com.caetanomilani.telepromptert3.painel.HttpTransport
import br.com.caetanomilani.telepromptert3.painel.MiniJson
import br.com.caetanomilani.telepromptert3.painel.PainelClient
import br.com.caetanomilani.telepromptert3.painel.PainelContract
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.PainelParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assert.assertNull
import org.junit.Test

class PainelApiTest {
    private val key = "pa_" + "A".repeat(32)

    /** Transporte falso: registra as chamadas e responde por função. */
    class Fake(val handler: (String, String, Map<String, String>) -> HttpResponse) : HttpTransport {
        val calls = ArrayList<Triple<String, String, Map<String, String>>>()
        override fun execute(method: String, url: String, headers: Map<String, String>): HttpResponse {
            calls.add(Triple(method, url, headers)); return handler(method, url, headers)
        }
    }

    private fun json(code: Int, body: String) = HttpResponse(code, mapOf("Content-Type" to "application/json"), body.toByteArray())

    // ---------------- JSON / parser ----------------

    @Test fun miniJsonLeTiposEEscapes() {
        val o = MiniJson.parseObject("""{"a":"x\"y\\nç","n":12,"d":1.5,"b":true,"z":null,"l":[1,"2",{"k":[]}]}""")
        assertEquals("x\"y\\nç", o["a"])
        assertEquals(12L, o["n"]); assertEquals(1.5, o["d"]); assertEquals(true, o["b"]); assertEquals(null, o["z"])
        assertEquals(3, MiniJson.asList(o["l"]).size)
        val back = MiniJson.parseObject(MiniJson.stringify(o))
        assertEquals(o, back)
    }

    @Test fun miniJsonRecusaLixo() {
        for (bad in listOf("{", "{\"a\":}", "[1,]", "{} x", "nul", "\"abc")) {
            try { MiniJson.parse(bad); fail("aceitou " + bad) } catch (_: MiniJson.ParseException) {}
        }
    }

    @Test fun listaNoCampoRoteiros() {
        val l = PainelParser.parseLista("""{"roteiros":[
            {"id":"r1","titulo":"Jejum e insulina","espacoNome":"Cuco","clienteNome":"Clínica X","versao":"h1","atualizadoEm":"2026-12-13T10:00:00Z","tamanho":2048,"extra":1},
            {"id":"r2","titulo":"Sono","clienteNome":"Rochinha","versao":7},
            {"titulo":"sem id"},
            {"id":"r1","titulo":"duplicado"}]}""")
        assertEquals(listOf("r1", "r2"), l.map { it.id })
        assertEquals("Jejum e insulina · Cuco", l[0].linha)
        assertEquals("h1", l[0].versao); assertEquals(2048L, l[0].tamanho); assertEquals("2026-12-13T10:00:00Z", l[0].atualizadoEm)
        assertEquals("7", l[1].versao)
        assertEquals("Sono · Rochinha", l[1].linha) // sem espacoNome usa clienteNome
    }

    @Test fun listaToleranteItensArrayPuroECamposAusentes() {
        assertEquals(listOf("a"), PainelParser.parseLista("""{"itens":[{"id":"a"}]}""").map { it.id })
        assertEquals(listOf("b"), PainelParser.parseLista("""[{"id":"b","titulo":"T"}]""").map { it.id })
        assertTrue(PainelParser.parseLista("""{"roteiros":[]}""").isEmpty())
        val x = PainelParser.parseLista("""[{"id":"c"}]""").single()
        assertEquals("", x.titulo); assertEquals("", x.versao); assertEquals(0L, x.tamanho)
        assertEquals("Roteiro sem título", x.linha)
        for (bad in listOf("""{"ok":true}""", "\"x\"", "<html>")) {
            try { PainelParser.parseLista(bad); fail("aceitou " + bad) } catch (_: PainelException) {}
        }
    }

    @Test fun conteudoDoRoteiro() {
        val c = PainelParser.parseRoteiro("""{"id":"r1","texto":"VÍDEO\r\nOlá //","versao":"h2","titulo":"Jejum","espacoNome":"Cuco"}""", "r1")
        assertEquals("VÍDEO\nOlá //", c.texto); assertEquals("h2", c.versao); assertEquals("Cuco", c.espacoNome)
        // embrulhado e sem id: usa o id pedido
        assertEquals("x", PainelParser.parseRoteiro("""{"roteiro":{"texto":"x","versao":"1"}}""", "r9").texto)
        try { PainelParser.parseRoteiro("""{"id":"r1","versao":"1"}""", "r1"); fail("sem texto") } catch (_: PainelException) {}
        try { PainelParser.parseRoteiro("""{"id":"outro","texto":"x"}""", "r1"); fail("id trocado") } catch (_: PainelException) {}
    }

    @Test fun mensagemDeErroDoServidor() {
        assertEquals("Chave inválida ou revogada.", PainelParser.errorMessage(401, """{"error":"Chave inválida ou revogada."}"""))
        assertEquals("Esta chave não vale para este espaço.", PainelParser.errorMessage(403, """{"error":"Esta chave não vale para este espaço."}"""))
        assertTrue(PainelParser.errorMessage(429, "").contains("Aguarde"))
        assertTrue(PainelParser.errorMessage(503, "<html>").contains("503"))
        assertTrue(PainelParser.errorMessage(404, "{}").isNotBlank())
    }

    // ---------------- Contrato ----------------

    @Test fun validacaoDaChave() {
        assertTrue(PainelContract.isValidKey(key))
        assertTrue(PainelContract.isValidKey("pa_abcDEF123_-abcDEF123_-"))
        assertFalse(PainelContract.isValidKey("pa_curta"))
        assertFalse(PainelContract.isValidKey("pk_" + "A".repeat(30)))
        assertFalse(PainelContract.isValidKey("pa_" + "A".repeat(81)))
        assertFalse(PainelContract.isValidKey("pa_" + "A".repeat(20) + "!"))
        assertEquals(key, PainelContract.cleanKey("  pa_AAAAAAAAAAAAAAAA\nAAAAAAAAAAAAAAAA \r\n"))
        assertEquals("pa_AAAA…", PainelContract.maskKey(key))
        assertFalse(PainelContract.maskKey(key).contains(key))
    }

    @Test fun decodificaUtf8SemBomENormalizaLinhas() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "TAKE 1\r\nOlá\rfim".toByteArray(Charsets.UTF_8)
        assertEquals("TAKE 1\nOlá\nfim", PainelContract.decodeText(bytes))
    }

    // ---------------- Cliente: só GET, só HTTPS ----------------

    @Test fun clienteSoAceitaGet() {
        val f = Fake { _, _, _ -> json(200, "{}") }
        val c = PainelClient(key, f)
        for (m in listOf("POST", "PUT", "PATCH", "DELETE", "HEAD", "get")) {
            try { c.request(m, "eu"); fail("aceitou " + m) } catch (_: PainelException) {}
        }
        assertTrue(f.calls.isEmpty())
        c.request("GET", "eu")
        assertEquals(1, f.calls.size)
        assertEquals("GET", f.calls[0].first)
        assertEquals(PainelContract.BASE + "eu", f.calls[0].second)
        assertEquals("Bearer " + key, f.calls[0].third["Authorization"])
    }

    @Test fun clienteSoHttpsNaBase() {
        for (b in listOf("http://painel.caetanomilani.com.br/api/agente/v1/", "https://outro.site/api/agente/v1/", "ftp://x/", "")) {
            try { PainelClient(key, Fake { _, _, _ -> json(200, "{}") }, b); fail("aceitou " + b) } catch (_: IllegalArgumentException) {}
        }
        assertTrue(PainelContract.BASE.startsWith("https://"))
    }

    @Test fun clienteNuncaChamaGuiaNemSaiDaBase() {
        val f = Fake { _, _, _ -> json(200, "{}") }
        val c = PainelClient(key, f)
        for (p in listOf("guia", "guia/lido", "guia?x=1", "/eu", "../eu", "https://evil/x")) {
            try { c.request("GET", p); fail("aceitou " + p) } catch (_: PainelException) {}
        }
        assertTrue(f.calls.isEmpty())
    }

    @Test fun rotasEErros() {
        val f = Fake { _, url, _ ->
            when {
                url.endsWith("/teleprompter") -> json(200, """{"roteiros":[{"id":"r1","titulo":"A","versao":"v1"}]}""")
                url.endsWith("/teleprompter/r1") -> json(200, """{"id":"r1","texto":"oi","versao":"v1"}""")
                url.endsWith("/teleprompter/r2") -> json(404, """{"error":"Roteiro não encontrado."}""")
                else -> json(401, "{}")
            }
        }
        val c = PainelClient(key, f)
        assertEquals("A", c.biblioteca().roteiros.single().titulo)
        assertEquals(PainelContract.BASE + "teleprompter", f.calls.last().second)
        assertEquals("oi", c.roteiro("r1").texto)
        assertEquals(PainelContract.BASE + "teleprompter/r1", f.calls.last().second)
        try { c.roteiro("r2"); fail() } catch (e: PainelException) { assertEquals(404, e.code); assertEquals("Roteiro não encontrado.", e.message) }
        assertTrue(f.calls.all { it.first == "GET" && it.third["Authorization"] == "Bearer " + key })
    }

    /** Resposta real do Painel (functions/agente.js + teleprompter-biblioteca.js): id = 24 hex, versao igual na lista e no item. */
    @Test fun contratoRealDoPainel() {
        val id = "0123456789abcdef01234567"
        val f = Fake { _, url, _ ->
            if (url.endsWith("/teleprompter")) json(200, """{"roteiros":[{"id":"$id","titulo":"Jejum e insulina","projeto":"20261213_Projeto0012_Jejum-e-insulina","numero":12,"espacoId":"0AbCdEf","espacoNome":"Cuco","clienteId":"principal","clienteNome":"Dr. Caetano Milani","versao":"a1b2c3d4e5f60718","atualizadoEm":"2026-12-13T18:00:00.000Z","tamanho":321}]}""")
            else json(200, """{"id":"$id","titulo":"Jejum e insulina","espacoNome":"Cuco","clienteNome":"Dr. Caetano Milani","versao":"a1b2c3d4e5f60718","atualizadoEm":"2026-12-13T18:00:00.000Z","tamanho":321,"texto":"STORY\n-\nCORTE\nPRÉ-VÍDEO\n-\nCORTE\nVÍDEO\nOi //\nCORTE\nPÓS-VÍDEO\n-\n"}""")
        }
        val c = PainelClient(key, f)
        val r = c.biblioteca().roteiros.single()
        assertEquals("Jejum e insulina · Cuco", r.linha); assertEquals(321L, r.tamanho)
        val t = c.roteiro(r.id)
        assertEquals(PainelContract.BASE + "teleprompter/" + id, f.calls.last().second) // id hex: nada a codificar
        assertEquals(r.versao, t.versao)
        assertTrue(t.texto.startsWith("STORY\n-\nCORTE"))
    }

    @Test fun semChave401EIdInvalido() {
        val f = Fake { _, _, _ -> json(401, "") }
        try { PainelClient(key, f).biblioteca(); fail() } catch (e: PainelException) { assertEquals(401, e.code); assertEquals("Chave inválida ou revogada.", e.message) }
        for (bad in listOf("", "../x", "a/b", "a b", "..")) {
            try { PainelClient(key, f).roteiro(bad); fail("aceitou " + bad) } catch (_: PainelException) {}
        }
        assertEquals(1, f.calls.size)
    }

    /** v0.4.3: a lista pode trazer "push" (aviso imediato). Sem ele, ou inválido, o app segue só com a consulta automática. */
    @Test fun listaComConfiguracaoDoPush() {
        val push = """"push":{"appId":"1:684769968378:android:0a1b2c3d4e5f6a7b","apiKey":"AIzaSy${"A".repeat(33)}","projectId":"caetanomilani-4ff6e","topicos":["tp_0123456789abcdef","tp_0123456789abcdef","TP_RUIM","tp_fedcba9876543210"]}"""
        val b = PainelParser.parseBiblioteca("""{"roteiros":[{"id":"r1","titulo":"A"}],$push}""")
        assertEquals(listOf("r1"), b.roteiros.map { it.id })
        val p = b.push!!
        assertEquals("684769968378", p.senderId)
        assertEquals(listOf("tp_0123456789abcdef", "tp_fedcba9876543210"), p.topicos) // repetido e estranho ignorados, em ordem
        assertNull(PainelParser.parseBiblioteca("""{"roteiros":[]}""").push)
        assertNull(PainelParser.parseBiblioteca("""[{"id":"r1"}]""").push)
        // configuração estranha = sem push (nunca quebra a lista)
        assertNull(PainelParser.parseBiblioteca("""{"roteiros":[],"push":{"appId":"x","apiKey":"y","projectId":"z","topicos":["tp_0123456789abcdef"]}}""").push)
        assertNull(PainelParser.parseBiblioteca("""{"roteiros":[],"push":{"appId":"1:684769968378:android:0a1b2c3d","apiKey":"AIzaSy${"A".repeat(33)}","projectId":"caetanomilani-4ff6e","topicos":[]}}""").push)
        assertNull(PainelParser.parseBiblioteca("""{"roteiros":[],"push":"ligado"}""").push)
        // ida e volta (guardada no celular)
        assertEquals(p, br.com.caetanomilani.telepromptert3.painel.PushConfig.fromMap(MiniJson.parseObject(MiniJson.stringify(p.toMap()))))
    }
}
