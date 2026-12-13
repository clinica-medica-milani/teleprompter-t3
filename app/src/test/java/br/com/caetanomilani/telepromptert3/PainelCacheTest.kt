package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.painel.CacheLogic
import br.com.caetanomilani.telepromptert3.painel.HttpResponse
import br.com.caetanomilani.telepromptert3.painel.HttpTransport
import br.com.caetanomilani.telepromptert3.painel.PainelArquivo
import br.com.caetanomilani.telepromptert3.painel.PainelCacheStore
import br.com.caetanomilani.telepromptert3.painel.PainelClient
import br.com.caetanomilani.telepromptert3.painel.PainelContract
import br.com.caetanomilani.telepromptert3.painel.PainelException
import br.com.caetanomilani.telepromptert3.painel.PainelSync
import br.com.caetanomilani.telepromptert3.painel.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PainelCacheTest {
    @get:Rule val tmp = TemporaryFolder()
    private val key = "pa_" + "B".repeat(30)

    @Test fun comparaMd5() {
        assertEquals(UpdateState.NEW, CacheLogic.compare(null, "abc", online = true))
        assertEquals(UpdateState.SAME, CacheLogic.compare("abc", "ABC", online = true))
        assertEquals(UpdateState.CHANGED, CacheLogic.compare("abc", "def", online = true))
        assertEquals(UpdateState.OFFLINE, CacheLogic.compare("abc", null, online = false))
        assertEquals(UpdateState.MISSING, CacheLogic.compare("abc", null, online = true))
    }

    /** Painel falso com um projeto e um arquivo cujo conteúdo pode mudar; offline = lança como sem internet. */
    private class FakePainel(var text: String) : HttpTransport {
        var offline = false
        val id = "file_tele_000001"
        val md5 get() = PainelContract.md5Hex(text.toByteArray())
        override fun execute(method: String, url: String, headers: Map<String, String>): HttpResponse {
            if (offline) throw PainelException("Sem internet", offline = true)
            val b = text.toByteArray()
            return if (url.contains("/baixar")) HttpResponse(200, mapOf("X-File-MD5" to md5), b)
            else HttpResponse(200, emptyMap(), ("""{"projeto":{"nome":"P1","arquivos":{"roteiros":[{"id":"$id","nome":"roteiro_1 - teleprompter.txt","tipo":"text/plain","md5":"$md5","alterado":"2026-12-12T10:00:00Z"}]}}}""").toByteArray())
        }
        fun arq() = PainelArquivo(id, "roteiro_1 - teleprompter.txt", "text/plain", 0, md5, "2026-12-12T10:00:00Z", "1")
    }

    @Test fun ciclo_novo_igual_mudou_offline() {
        val dir = tmp.newFolder("painel")
        val store = PainelCacheStore(dir) { 1000L }
        val fake = FakePainel("﻿TAKE 1\r\nOlá")
        val sync = PainelSync(PainelClient(key, fake), store)

        // novo: baixa e guarda com metadados
        assertNull(store.get(fake.id))
        val e = sync.download("S1", "P1", fake.arq())
        assertEquals("TAKE 1\nOlá", store.readText(fake.id))
        assertEquals(fake.md5, e.md5)
        assertEquals("S1", e.space); assertEquals("P1", e.projeto); assertEquals(1000L, e.baixadoEm)
        assertEquals("painel:" + fake.id, e.scriptId)

        // igual
        assertEquals(UpdateState.SAME, sync.checkUpdates().single().state)
        assertFalse(store.get(fake.id)!!.updateAvailable)

        // mudou no painel: selo de atualização, cache antigo continua
        fake.text = "TAKE 1\nNovo texto"
        val r = sync.checkUpdates().single()
        assertEquals(UpdateState.CHANGED, r.state)
        assertTrue(store.get(fake.id)!!.updateAvailable)
        assertEquals("TAKE 1\nOlá", store.readText(fake.id))

        // offline: usa o cache, não marca nada novo
        fake.offline = true
        assertEquals(UpdateState.OFFLINE, sync.checkUpdates().single().state)
        assertEquals("TAKE 1\nOlá", store.readText(fake.id))

        // atualizar: baixa de novo e substitui
        fake.offline = false
        sync.download("S1", "P1", fake.arq())
        assertEquals("TAKE 1\nNovo texto", store.readText(fake.id))
        assertFalse(store.get(fake.id)!!.updateAvailable)
        assertEquals(1, store.list().size)
    }

    @Test fun removerApagaSoOCacheLocal() {
        val dir = tmp.newFolder("painel")
        val store = PainelCacheStore(dir)
        val fake = FakePainel("abc")
        PainelSync(PainelClient(key, fake), store).download("S1", "P1", fake.arq())
        store.remove(fake.id)
        assertTrue(store.list().isEmpty())
        assertNull(store.readText(fake.id))
        assertFalse(File(dir, fake.id + ".txt").exists())
    }

    @Test fun semChaveTudoOffline() {
        val dir = tmp.newFolder("painel")
        val store = PainelCacheStore(dir)
        val fake = FakePainel("abc")
        PainelSync(PainelClient(key, fake), store).download("S1", "P1", fake.arq())
        val r = PainelSync(null, store).checkUpdates()
        assertEquals(UpdateState.OFFLINE, r.single().state)
    }

    @Test fun indiceCorrompidoNaoQuebra() {
        val dir = tmp.newFolder("painel")
        File(dir, "index.json").writeText("{lixo")
        assertTrue(PainelCacheStore(dir).list().isEmpty())
    }
}
