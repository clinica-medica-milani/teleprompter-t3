package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.painel.HttpResponse
import br.com.caetanomilani.telepromptert3.painel.HttpTransport
import br.com.caetanomilani.telepromptert3.painel.MiniJson
import br.com.caetanomilani.telepromptert3.painel.PainelClient
import br.com.caetanomilani.telepromptert3.painel.PainelContract
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.PainelParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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

    @Test fun parseEu() {
        val eu = PainelParser.parseEu("""{"agente":"tele","nome":"Teleprompter","spaces":["0AAA111","0BBB222"],"atividades":["ler"],"guia":{"versao":3},"extra":1}""")
        assertEquals("tele", eu.agente); assertEquals("Teleprompter", eu.nome)
        assertEquals(listOf("0AAA111", "0BBB222"), eu.spaces)
        val vazio = PainelParser.parseEu("{}")
        assertEquals("", vazio.nome); assertTrue(vazio.spaces.isEmpty())
    }

    @Test fun parseProjetos() {
        val l = PainelParser.parseProjetos("""{"space":"0AAA","faltam":[],"projetos":[
            {"nome":"0011 - Vitamina D","numero":"0011","data":"2026-12-10","tema":"Vitamina D","tipo":"video","pastas":{"x":"y"}},
            {"nome":"0010 - Sono","numero":10,"data":"2026-12-01","tipo":"imagem"},
            {"numero":"9"}]}""")
        assertEquals(2, l.size)
        assertEquals("0011 - Vitamina D", l[0].nome); assertEquals("video", l[0].tipo)
        assertEquals("10", l[1].numero); assertEquals("", l[1].tema)
    }

    @Test fun parseProjetoComRoteiros() {
        val d = PainelParser.parseProjeto("""{"space":"0AAA","projeto":{"nome":"0011 - Vitamina D","arquivos":{
            "roteiros":[
              {"id":"file_tele_000001","nome":"roteiro_5 - teleprompter.txt","tipo":"text/plain","tamanho":"2048","md5":"abc","alterado":"2026-12-12T10:00:00.000Z","numero":5,"por":"x"},
              {"id":"file_docx_00002","nome":"roteiro_5 - roteiro.docx","tipo":"application/vnd.openxmlformats-officedocument.wordprocessingml.document","tamanho":100},
              {"nome":"sem id"}],
            "crus":[{"id":"zzz"}]}}}""")
        assertEquals("0011 - Vitamina D", d.nome)
        assertEquals(2, d.roteiros.size)
        assertEquals(2048L, d.roteiros[0].tamanho); assertEquals("5", d.roteiros[0].numero)
        assertEquals(listOf("file_tele_000001"), d.teleprompters.map { it.id })
        assertTrue(PainelParser.parseProjeto("""{"projeto":{}}""").roteiros.isEmpty())
    }

    @Test fun mensagemDeErroDoServidor() {
        assertEquals("Chave inválida ou revogada.", PainelParser.errorMessage(401, """{"error":"Chave inválida ou revogada."}"""))
        assertEquals("Esta chave não vale para este espaço.", PainelParser.errorMessage(403, """{"error":"Esta chave não vale para este espaço."}"""))
        assertTrue(PainelParser.errorMessage(429, "").contains("Aguarde"))
        assertTrue(PainelParser.errorMessage(503, "<html>").contains("503"))
        assertTrue(PainelParser.errorMessage(404, "{}").isNotBlank())
    }

    // ---------------- Contrato ----------------

    @Test fun filtroTeleprompterTxt() {
        assertTrue(PainelContract.isTeleprompterFile("roteiro_5 - teleprompter.txt", "text/plain"))
        assertTrue(PainelContract.isTeleprompterFile("teleprompter_v2.txt", ""))
        assertTrue(PainelContract.isTeleprompterFile("Roteiro_12 - TELEPRÓMPTER final.TXT", ""))
        assertTrue(PainelContract.isTeleprompterFile("texto teleprompter", "text/plain"))
        assertFalse(PainelContract.isTeleprompterFile("roteiro_5 - teleprompter.docx", "application/msword"))
        assertFalse(PainelContract.isTeleprompterFile("roteiro_5 - roteiro.txt", "text/plain"))
        assertFalse(PainelContract.isTeleprompterFile("roteiro_5 - telepromp.txt", "text/plain"))
        assertFalse(PainelContract.isTeleprompterFile("teleprompter.pdf", "application/pdf"))
    }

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
                url.endsWith("/eu") -> json(200, """{"agente":"t","nome":"Tele","spaces":["S1"]}""")
                url.contains("projetos/") -> json(200, """{"projeto":{"nome":"0011 - A B","arquivos":{"roteiros":[]}}}""")
                url.contains("projetos?") -> json(403, """{"error":"Esta chave não vale para este espaço."}""")
                else -> json(404, "{}")
            }
        }
        val c = PainelClient(key, f)
        assertEquals("Tele", c.eu().nome)
        c.projeto("S 1", "0011 - A B")
        assertEquals(PainelContract.BASE + "projetos/0011%20-%20A%20B?space=S%201", f.calls.last().second)
        try { c.projetos("S1"); fail() } catch (e: PainelException) {
            assertEquals(403, e.code); assertEquals("Esta chave não vale para este espaço.", e.message)
        }
    }

    // ---------------- Download por Range + MD5 ----------------

    private fun rangeServer(data: ByteArray, md5Header: String? = PainelContract.md5Hex(data)): Fake = Fake { _, url, h ->
        assertTrue(url.endsWith("/arquivos/file_tele_000001/baixar"))
        val m = Regex("bytes=(\\d+)-(\\d+)").find(h["Range"] ?: "")!!
        val a = m.groupValues[1].toInt(); val b = minOf(m.groupValues[2].toInt(), data.size - 1)
        val hd = HashMap<String, String>()
        md5Header?.let { hd["X-File-MD5"] = it }
        hd["X-File-Size"] = data.size.toString()
        hd["Content-Range"] = "bytes $a-$b/${data.size}"
        HttpResponse(206, hd, data.copyOfRange(a, b + 1))
    }

    @Test fun downloadEmFatiasJuntaEConfereMd5() {
        val data = ("TAKE 1\nOlá, mundo!\n".repeat(50)).toByteArray(Charsets.UTF_8)
        val f = rangeServer(data)
        val got = PainelClient(key, f).baixar("file_tele_000001", PainelContract.md5Hex(data), slice = 100)
        assertArrayEquals(data, got)
        val expectedCalls = (data.size + 99) / 100
        assertEquals(expectedCalls, f.calls.size)
        assertEquals("bytes=0-99", f.calls[0].third["Range"])
        assertEquals("bytes=100-199", f.calls[1].third["Range"])
        assertTrue(f.calls.all { it.first == "GET" })
    }

    @Test fun downloadRespostaInteira200() {
        val data = "texto curto".toByteArray()
        val f = Fake { _, _, _ -> HttpResponse(200, mapOf("X-File-MD5" to PainelContract.md5Hex(data)), data) }
        assertArrayEquals(data, PainelClient(key, f).baixar("file_tele_000001"))
        assertEquals(1, f.calls.size)
    }

    @Test fun downloadMd5DiferenteFalha() {
        val data = "conteudo".toByteArray()
        try { PainelClient(key, rangeServer(data, md5Header = "0".repeat(32))).baixar("file_tele_000001", slice = 3); fail() }
        catch (e: PainelException) { assertTrue(e.message!!.contains("MD5")) }
        try { PainelClient(key, rangeServer(data, md5Header = null)).baixar("file_tele_000001", expectedMd5 = "f".repeat(32), slice = 3); fail() }
        catch (e: PainelException) { assertTrue(e.message!!.contains("MD5")) }
    }

    @Test fun downloadErroDoServidorEIdInvalido() {
        val f = Fake { _, _, _ -> json(401, """{"error":"Chave inválida ou revogada."}""") }
        try { PainelClient(key, f).baixar("file_tele_000001"); fail() } catch (e: PainelException) { assertEquals("Chave inválida ou revogada.", e.message) }
        try { PainelClient(key, f).baixar("../x"); fail() } catch (_: PainelException) {}
        assertEquals(1, f.calls.size)
    }

    @Test fun contentRange() {
        assertEquals(Triple(0L, 99L, 1000L), PainelClient.parseContentRange("bytes 0-99/1000"))
        assertEquals(null, PainelClient.parseContentRange("bytes */1000"))
        assertEquals(null, PainelClient.parseContentRange(null))
        assertEquals(null, PainelClient.parseContentRange("bytes 5-2/10"))
    }
}
