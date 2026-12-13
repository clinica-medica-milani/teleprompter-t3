package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.Indice
import br.com.caetanomilani.telepromptert3.data.Script
import br.com.caetanomilani.telepromptert3.painel.CachedScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.2: seções do índice e "Já gravei" / "Voltar para a lista". */
class IndiceTest {
    private fun p(id: String, em: Long, velho: Boolean = false) =
        CachedScript(id, "T$id", "Cuco", "v1", em, versaoPainel = if (velho) "v2" else "v1")
    private fun t(id: String, em: Long = 0) = Script(id, "Texto $id", "corpo", em)

    @Test fun semGravadosTudoNasSecoesNormais() {
        val s = Indice.montar(listOf(p("a", 1), p("b", 2, velho = true), p("c", 3)), listOf(t("x"), t("y")), emptyMap())
        // Do Painel: desatualizado primeiro, depois o baixado mais recente
        assertEquals(listOf("b", "c", "a"), s.doPainel.map { it.id })
        assertEquals(listOf("x", "y"), s.meusTextos.map { it.id })
        assertTrue(s.gravados.isEmpty())
    }

    @Test fun jaGraveiVaiParaGravadosNoFimEVoltarDesfaz() {
        var m = Indice.marcarGravado(emptyMap(), "painel:a", 100)
        m = Indice.marcarGravado(m, "x", 200)
        var s = Indice.montar(listOf(p("a", 1), p("c", 3)), listOf(t("x"), t("y")), m)
        assertEquals(listOf("c"), s.doPainel.map { it.id })
        assertEquals(listOf("y"), s.meusTextos.map { it.id })
        // Gravados: o marcado por último primeiro, misturando Painel e textos
        assertEquals(listOf("x", "painel:a"), s.gravados.map { it.id })
        assertTrue(s.gravados[0] is Indice.Item.Texto && s.gravados[1] is Indice.Item.DoPainel)
        // a ordem das seções no índice: gravados sempre por último
        assertEquals(listOf("painel:c", "y", "x", "painel:a"), s.ids)

        m = Indice.voltarParaLista(m, "painel:a")
        s = Indice.montar(listOf(p("a", 1), p("c", 3)), listOf(t("x"), t("y")), m)
        assertEquals(listOf("c", "a"), s.doPainel.map { it.id })
        assertEquals(listOf("x"), s.gravados.map { it.id })
    }

    @Test fun gravadoComVersaoNovaContinuaEmGravadosComAviso() {
        val s = Indice.montar(listOf(p("a", 1, velho = true)), emptyList(), mapOf("painel:a" to 5L))
        assertTrue(s.doPainel.isEmpty())
        val g = s.gravados.single() as Indice.Item.DoPainel
        assertTrue(g.c.desatualizado) // o cartão mostra o aviso piscando
    }

    @Test fun marcarDeNovoAtualizaAHoraEApagadoSomeDaMemoria() {
        var m = Indice.marcarGravado(emptyMap(), "x", 1)
        m = Indice.marcarGravado(m, "y", 2)
        m = Indice.marcarGravado(m, "x", 3)
        assertEquals(listOf("x", "y"), Indice.montar(emptyList(), listOf(t("x"), t("y")), m).gravados.map { it.id })
        assertEquals(mapOf("y" to 2L), Indice.limpar(m, listOf("y", "z")))
    }
}
