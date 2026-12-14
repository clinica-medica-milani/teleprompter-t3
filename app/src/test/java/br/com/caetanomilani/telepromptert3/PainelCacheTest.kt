package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.painel.BibliotecaLogic
import br.com.caetanomilani.telepromptert3.painel.BibliotecaLogic.Estado
import br.com.caetanomilani.telepromptert3.painel.CachedScript
import br.com.caetanomilani.telepromptert3.painel.HttpResponse
import br.com.caetanomilani.telepromptert3.painel.HttpTransport
import br.com.caetanomilani.telepromptert3.painel.PainelCacheStore
import br.com.caetanomilani.telepromptert3.painel.PainelClient
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.PainelSync
import br.com.caetanomilani.telepromptert3.painel.RoteiroResumo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Biblioteca do Painel (v0.4.0): lista única, Baixados, versão desatualizada, fora do Painel, avisos. */
class PainelCacheTest {
    @get:Rule val tmp = TemporaryFolder()
    private val key = "pa_" + "B".repeat(30)

    private fun r(id: String, v: String, t: String = "T$id", e: String = "Cuco") = RoteiroResumo(id, t, e, "", v)
    private fun c(id: String, v: String, painel: String = v, em: Long = 1) =
        CachedScript(id, "T$id", "Cuco", v, em, versaoPainel = painel)

    /** Servidor falso da biblioteca: [lista] e [textos] podem mudar durante o teste; [online] = false simula sem internet. */
    private class Server {
        var lista = mutableListOf<Triple<String, String, String>>() // id, versao, texto
        var online = true
        var calls = 0
        val transport = HttpTransport { m, url, _ ->
            calls++
            assertEquals("GET", m)
            if (!online) throw PainelException("Sem internet.", offline = true)
            val path = url.substringAfter("/api/agente/v1/")
            if (path == "teleprompter") HttpResponse(200, emptyMap(), ("{\"roteiros\":[" + lista.joinToString(",") {
                "{\"id\":\"${it.first}\",\"titulo\":\"Título ${it.first}\",\"espacoNome\":\"Cuco\",\"versao\":\"${it.second}\"}"
            } + "]}").toByteArray())
            else {
                val id = path.removePrefix("teleprompter/")
                val x = lista.firstOrNull { it.first == id }
                if (x == null) HttpResponse(404, emptyMap(), "{}".toByteArray())
                else HttpResponse(200, emptyMap(), ("{\"id\":\"$id\",\"texto\":\"${x.third}\",\"versao\":\"${x.second}\"}").toByteArray())
            }
        }
    }

    @Test fun estadosDaLinha() {
        assertEquals(Estado.NAO_BAIXADO, BibliotecaLogic.estado(r("a", "1"), null))
        assertEquals(Estado.BAIXADO, BibliotecaLogic.estado(r("a", "1"), c("a", "1")))
        assertEquals(Estado.BAIXADO, BibliotecaLogic.estado(r("a", "1"), c("a", "1").copy(versao = "1")))
        assertEquals(Estado.DESATUALIZADO, BibliotecaLogic.estado(r("a", "2"), c("a", "1")))
        // sem lista do Painel agora (sem internet): vale o que ficou guardado na cópia
        assertEquals(Estado.DESATUALIZADO, BibliotecaLogic.estado(null, c("a", "1", painel = "2")))
        assertEquals(Estado.BAIXADO, BibliotecaLogic.estado(null, c("a", "1")))
        // versão em branco nunca acusa "desatualizado"
        assertFalse(BibliotecaLogic.versaoMudou("1", "")); assertFalse(BibliotecaLogic.versaoMudou("", "2"))
        assertFalse(BibliotecaLogic.versaoMudou("abc", "ABC"))
    }

    @Test fun montarTopoEBaixados() {
        val remotos = listOf(r("novo", "1"), r("emdia", "1"), r("velho", "2"))
        val locais = listOf(c("emdia", "1"), c("velho", "1"), c("apagado", "1", em = 5))
        val l = BibliotecaLogic.montar(remotos, locais)
        // em cima: desatualizado primeiro, depois não baixado
        assertEquals(listOf("velho", "novo"), l.topo.map { it.id })
        assertEquals(listOf(Estado.DESATUALIZADO, Estado.NAO_BAIXADO), l.topo.map { it.estado })
        // Baixados: só os em dia; o que saiu do Painel ("apagado") não aparece mais (v0.4.3: é apagado na consulta)
        assertEquals(listOf("emdia"), l.baixados.map { it.id })
        assertTrue(l.baixados.all { it.baixado })
        assertEquals("Tnovo · Cuco", l.topo[1].texto)
    }

    @Test fun montarSemInternetMostraSoAsCopias() {
        val l = BibliotecaLogic.montar(null, listOf(c("a", "1", painel = "2"), c("b", "1")))
        assertEquals(listOf("a"), l.topo.map { it.id })
        assertEquals(listOf("b"), l.baixados.map { it.id })
        assertTrue(BibliotecaLogic.montar(null, emptyList()).let { it.topo.isEmpty() && it.baixados.isEmpty() })
    }

    @Test fun cicloBaixarAtualizarSumir() {
        val srv = Server().apply { lista.add(Triple("r1", "v1", "VIDEO")) }
        val store = PainelCacheStore(File(tmp.root, "painel"), now = { 1000L })
        val sync = PainelSync(PainelClient(key, srv.transport), store)

        // 1) lista: não baixado, em cima
        var q = sync.consultar()
        assertEquals(listOf("r1"), BibliotecaLogic.montar(q.remotos, store.list()).topo.map { it.id })

        // 2) baixar: vai para Baixados, com a versão guardada e o texto no celular
        val e = sync.download("r1", q.remotos!!.single())
        assertEquals("v1", e.versao); assertEquals("Título r1 · Cuco", e.linha)
        assertEquals("VIDEO", store.readText("r1"))
        assertEquals(listOf("r1"), BibliotecaLogic.montar(q.remotos, store.list()).baixados.map { it.id })
        assertFalse(store.get("r1")!!.desatualizado)

        // 3) Painel muda a versão: volta para cima como DESATUALIZADO e a cópia sabe disso (também offline)
        srv.lista[0] = Triple("r1", "v2", "VIDEO novo")
        q = sync.consultar()
        assertTrue(store.get("r1")!!.desatualizado)
        assertEquals(Estado.DESATUALIZADO, BibliotecaLogic.montar(q.remotos, store.list()).topo.single().estado)
        assertEquals(Estado.DESATUALIZADO, BibliotecaLogic.montar(null, store.list()).topo.single().estado)

        // 4) baixar de novo: em dia
        sync.download("r1", q.remotos!!.single())
        assertFalse(store.get("r1")!!.desatualizado)
        assertEquals("VIDEO novo", store.readText("r1"))

        // 5) sem internet: nada muda, a cópia continua
        srv.online = false
        q = sync.consultar()
        assertTrue(q.offline); assertTrue(q.erro!!.offline)
        assertEquals("VIDEO novo", store.readText("r1"))

        // 6) aprovado/apagado no Painel (v0.4.3): na consulta seguinte some da lista E do celular (cópia e texto)
        srv.online = true; srv.lista.clear()
        q = sync.consultar()
        assertEquals(listOf("r1"), q.removidos.map { it.id })
        val l = BibliotecaLogic.montar(q.remotos, store.list())
        assertTrue(l.topo.isEmpty() && l.baixados.isEmpty())
        assertNull(store.get("r1")); assertNull(store.readText("r1"))
    }

    @Test fun listaGuardadaParaUsoOffline() {
        val srv = Server().apply { lista.add(Triple("r1", "v1", "x")); lista.add(Triple("r2", "v1", "y")) }
        val store = PainelCacheStore(File(tmp.root, "p"))
        assertNull(store.loadLista())
        PainelSync(PainelClient(key, srv.transport), store).consultar()
        assertEquals(listOf("r1", "r2"), store.loadLista()!!.map { it.id })
        store.forgetRemote()
        assertNull(store.loadLista())
    }

    @Test fun avisosAtualizadoENovoSemRepetir() {
        val locais = listOf(c("a", "1"))
        // 1ª consulta: só memoriza (não notifica a biblioteca inteira como "nova")
        var (av, mem) = BibliotecaLogic.avisos(listOf(r("a", "1"), r("b", "1")), locais, BibliotecaLogic.Memoria.VAZIA)
        assertTrue(av.isEmpty()); assertTrue(mem.iniciada)
        // roteiro novo "c" e "a" atualizado
        BibliotecaLogic.avisos(listOf(r("a", "2", "Jejum e insulina"), r("b", "1"), r("c", "1", "Sono")), locais, mem).let { (x, m) -> av = x; mem = m }
        assertEquals(setOf("a", "c"), av.map { it.id }.toSet())
        assertEquals("Roteiro atualizado: Jejum e insulina · Cuco", av.first { it.id == "a" }.texto)
        assertEquals("Roteiro novo: Sono · Cuco", av.first { it.id == "c" }.texto)
        // mesma situação de novo: nada repetido
        assertTrue(BibliotecaLogic.avisos(listOf(r("a", "2"), r("b", "1"), r("c", "1")), locais, mem).first.isEmpty())
        // outra versão nova de "a": avisa de novo
        assertEquals(listOf("a"), BibliotecaLogic.avisos(listOf(r("a", "3"), r("b", "1"), r("c", "1")), locais, mem).first.map { it.id })
        // memória sobrevive a ida e volta em JSON
        assertEquals(mem, BibliotecaLogic.Memoria.fromMap(br.com.caetanomilani.telepromptert3.painel.MiniJson.parseObject(
            br.com.caetanomilani.telepromptert3.painel.MiniJson.stringify(mem.toMap()))))
    }

    @Test fun consultarCalculaAvisosEGuardaMemoria() {
        val srv = Server().apply { lista.add(Triple("r1", "v1", "x")) }
        val store = PainelCacheStore(File(tmp.root, "m"))
        val sync = PainelSync(PainelClient(key, srv.transport), store)
        assertTrue(sync.consultar().avisos.isEmpty())
        sync.download("r1")
        srv.lista[0] = Triple("r1", "v2", "x2"); srv.lista.add(Triple("r2", "v1", "y"))
        val av = sync.consultar().avisos
        assertEquals(listOf(BibliotecaLogic.Tipo.ATUALIZADO, BibliotecaLogic.Tipo.NOVO), av.map { it.tipo })
        assertTrue(sync.consultar().avisos.isEmpty()) // não repete
    }

    @Test fun removerApagaSoACopiaLocal() {
        val srv = Server().apply { lista.add(Triple("r1", "v1", "x")) }
        val store = PainelCacheStore(File(tmp.root, "rm"))
        PainelSync(PainelClient(key, srv.transport), store).download("r1")
        val before = srv.calls
        store.remove("r1")
        assertNull(store.get("r1")); assertNull(store.readText("r1"))
        assertEquals(before, srv.calls) // nada foi pedido ao painel
    }

    @Test fun semChaveNaoConsultaNemBaixa() {
        val store = PainelCacheStore(File(tmp.root, "x"))
        val q = PainelSync(null, store).consultar()
        assertTrue(q.offline); assertTrue(q.avisos.isEmpty())
        try { PainelSync(null, store).download("r1"); org.junit.Assert.fail() } catch (_: PainelException) {}
    }

    @Test fun indiceCorrompidoECopiaDaV03ContinuamFuncionando() {
        val dir = File(tmp.root, "c").apply { mkdirs() }
        File(dir, "index.json").writeText("{lixo")
        assertTrue(PainelCacheStore(dir).list().isEmpty())
        // cópia baixada pela v0.3.x (projeto/arquivo): continua abrindo enquanto não houver consulta
        File(dir, "index.json").writeText("""[{"space":"S","projeto":"0011 - Sono","fileId":"file_abc_123","nome":"roteiro_1 - teleprompter.txt","md5":"m","alterado":"","baixadoEm":5}]""")
        File(dir, "file_abc_123.txt").writeText("TAKE 1\nOi")
        val s = PainelCacheStore(dir)
        val old = s.list().single()
        assertEquals("file_abc_123", old.id); assertFalse(old.desatualizado)
        assertEquals("TAKE 1\nOi", s.readText(old.id))
        assertEquals(Estado.BAIXADO, BibliotecaLogic.montar(null, s.list()).baixados.single().estado)
        // ...e, como não existe na biblioteca nova, sai na primeira consulta com sucesso
        assertEquals(listOf("file_abc_123"), s.applyRemote(listOf(r("r1", "1"))).map { it.id })
        assertTrue(s.list().isEmpty()); assertNull(s.readText("file_abc_123"))
    }

    /** v0.4.3: ☁ pisca enquanto houver roteiro NOVO não baixado; para quando todos estiverem no celular. */
    @Test fun novosParaBaixarFazANuvemPiscar() {
        val remotos = listOf(r("a", "1"), r("b", "1"), r("c", "2"))
        assertEquals(0, BibliotecaLogic.novosParaBaixar(null, emptyList())) // sem lista (sem chave/nunca consultado)
        assertEquals(3, BibliotecaLogic.novosParaBaixar(remotos, emptyList()))
        assertEquals(1, BibliotecaLogic.novosParaBaixar(remotos, listOf(c("a", "1"), c("c", "1")))) // "c" desatualizado não conta como novo
        assertEquals(0, BibliotecaLogic.novosParaBaixar(remotos, listOf(c("a", "1"), c("b", "1"), c("c", "1"))))
        assertEquals(0, BibliotecaLogic.novosParaBaixar(emptyList(), listOf(c("a", "1"))))
    }

    /** v0.4.3: o que saiu da biblioteca do Painel (aprovado/apagado) é apagado do celular; o resto fica intacto. */
    @Test fun roteiroQueSaiuDoPainelSomeDoCelular() {
        assertEquals(listOf("x"), BibliotecaLogic.sairam(listOf(r("a", "1")), listOf(c("a", "1"), c("x", "1"))).map { it.id })
        assertTrue(BibliotecaLogic.sairam(listOf(r("a", "1")), listOf(c("a", "1"))).isEmpty())

        val srv = Server().apply { lista.add(Triple("r1", "v1", "UM")); lista.add(Triple("r2", "v1", "DOIS")) }
        val store = PainelCacheStore(File(tmp.root, "sai"))
        val sync = PainelSync(PainelClient(key, srv.transport), store)
        sync.consultar(); sync.download("r1"); sync.download("r2")
        store.updateText("r2", "DOIS editado") // até a cópia editada sai (preferência: não ficar roteiro velho)
        srv.lista.removeAt(1)
        // sem internet: nada é apagado
        srv.online = false
        assertTrue(sync.consultar().removidos.isEmpty()); assertEquals(2, store.list().size)
        srv.online = true
        val q = sync.consultar()
        assertEquals(listOf("r2"), q.removidos.map { it.id })
        assertEquals("painel:r2", q.removidos.single().scriptId) // para esquecer configuração e marca de Gravado
        assertEquals(listOf("r1"), store.list().map { it.id })
        assertEquals("UM", store.readText("r1")); assertNull(store.readText("r2"))
        assertEquals(listOf("r1"), store.loadLista()!!.map { it.id })
        // biblioteca vazia (todos aprovados): sai tudo
        srv.lista.clear()
        assertEquals(listOf("r1"), sync.consultar().removidos.map { it.id })
        assertTrue(store.list().isEmpty())
    }
}
