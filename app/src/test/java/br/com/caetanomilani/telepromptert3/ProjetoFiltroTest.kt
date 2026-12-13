package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.painel.EspacoNome
import br.com.caetanomilani.telepromptert3.painel.PainelParser
import br.com.caetanomilani.telepromptert3.painel.PainelProjeto
import br.com.caetanomilani.telepromptert3.painel.ProjetoFiltro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjetoFiltroTest {
    private fun p(tipo: String = "video", aprovado: Boolean? = false, temCru: Boolean? = false) =
        PainelProjeto("20261213_Projeto0012_X", "12", "2026-12-13", "X", tipo, aprovado, temCru)

    @Test fun ambosFalseAparece() = assertTrue(ProjetoFiltro.emDesenvolvimento(p()))

    @Test fun aprovadoSome() = assertFalse(ProjetoFiltro.emDesenvolvimento(p(aprovado = true)))

    @Test fun comCruSome() = assertFalse(ProjetoFiltro.emDesenvolvimento(p(temCru = true)))

    @Test fun aprovadoEComCruSome() = assertFalse(ProjetoFiltro.emDesenvolvimento(p(aprovado = true, temCru = true)))

    @Test fun imagemSome() {
        assertFalse(ProjetoFiltro.emDesenvolvimento(p(tipo = "imagem")))
        assertFalse(ProjetoFiltro.emDesenvolvimento(p(tipo = "carrossel")))
        assertTrue(ProjetoFiltro.emDesenvolvimento(p(tipo = "VIDEO")))
    }

    @Test fun campoAusenteApiAntigaAparece() {
        assertTrue(ProjetoFiltro.emDesenvolvimento(p(aprovado = null, temCru = null)))
        assertTrue(ProjetoFiltro.emDesenvolvimento(p(tipo = "", aprovado = null, temCru = null)))
        assertFalse(ProjetoFiltro.emDesenvolvimento(p(aprovado = null, temCru = true)))
        assertFalse(ProjetoFiltro.emDesenvolvimento(p(aprovado = true, temCru = null)))
    }

    @Test fun parserLeCamposNovosEAusentesSemQuebrar() {
        val l = PainelParser.parseProjetos("""{"space":"S","faltam":[],"projetos":[
            {"nome":"20261213_Projeto0012_A","numero":12,"data":"2026-12-13","tema":"A","tipo":"video","pastas":{},"aprovado":false,"temCru":false},
            {"nome":"20261206_Projeto0009_Coracao","numero":9,"data":"2026-12-06","tema":"Coracao","tipo":"video","pastas":{},"aprovado":true,"temCru":true},
            {"nome":"20261205_Projeto0008_B","numero":8,"data":"2026-12-05","tema":"B","tipo":"video","pastas":{},"aprovado":false,"temCru":true},
            {"nome":"20261204_Projeto0007_C","numero":7,"data":"2026-12-04","tema":"C","tipo":"imagem","pastas":{},"aprovado":false,"temCru":false},
            {"nome":"20261203_Projeto0006_Antigo","numero":6,"data":"2026-12-03","tema":"Antigo","tipo":"video","pastas":{}},
            {"nome":"20261202_Projeto0005_Estranho","numero":5,"tipo":"video","aprovado":"sim","temCru":0}]}""")
        assertEquals(6, l.size)
        assertEquals(false, l[0].aprovado); assertEquals(true, l[1].temCru)
        assertNull(l[4].aprovado); assertNull(l[4].temCru)
        assertNull(l[5].aprovado) // tipo errado = ausente, não quebra
        assertEquals(
            listOf("20261213_Projeto0012_A", "20261203_Projeto0006_Antigo", "20261202_Projeto0005_Estranho"),
            ProjetoFiltro.filtrar(l).map { it.nome }
        )
    }

    @Test fun listaFiltradaVaziaTemMensagem() {
        assertTrue(ProjetoFiltro.filtrar(listOf(p(aprovado = true), p(tipo = "imagem"))).isEmpty())
        assertEquals("Nenhum projeto em desenvolvimento neste parceiro.", ProjetoFiltro.VAZIO)
    }

    // ---------------- nomes dos parceiros ----------------

    @Test fun euComEspacosNomeados() {
        val eu = PainelParser.parseEu("""{"agente":"t","nome":"Tele","spaces":["0AAA1111","0BBB2222","0CCC3333"],
            "espacos":[{"id":"0AAA1111","nome":"Cuco"},{"id":"0BBB2222","nome":" Rochinha "},{"id":"0CCC3333"},{"nome":"sem id"},"lixo"]}""")
        assertEquals(listOf("0AAA1111", "0BBB2222", "0CCC3333"), eu.spaces)
        assertEquals(mapOf("0AAA1111" to "Cuco", "0BBB2222" to "Rochinha"), eu.nomesEspacos)
    }

    @Test fun euApiAntigaSemEspacos() {
        val eu = PainelParser.parseEu("""{"agente":"t","nome":"Tele","spaces":["0AAA1111"]}""")
        assertEquals(listOf("0AAA1111"), eu.spaces)
        assertTrue(eu.nomesEspacos.isEmpty())
    }

    @Test fun apelidoTemPrioridadeDepoisNomeRealDepoisId() {
        assertEquals("Canal do Cuco", EspacoNome.label("0AAA1111222233", 0, "Canal do Cuco", "Cuco"))
        assertEquals("Cuco", EspacoNome.label("0AAA1111222233", 0, "", "Cuco"))
        assertEquals("Cuco", EspacoNome.label("0AAA1111222233", 0, null, " Cuco "))
        assertEquals("Espaço 2 · 0AAA11…2233", EspacoNome.label("0AAA1111222233", 1, " ", ""))
        assertEquals("Espaço · abc", EspacoNome.label("abc", -1, null, null))
    }
}
