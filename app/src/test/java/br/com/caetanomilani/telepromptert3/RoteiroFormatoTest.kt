package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.Animacoes
import br.com.caetanomilani.telepromptert3.core.RoteiroFormato
import br.com.caetanomilani.telepromptert3.core.RoteiroFormato.Tipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoteiroFormatoTest {

    private fun trechos(r: RoteiroFormato.Resultado, t: Tipo) = r.trechos.filter { it.tipo == t }.map { r.texto.substring(it.inicio, it.fim) }

    private val completo = """
STORY
-
CORTE
PRÉ-VÍDEO
-
CORTE
VÍDEO
Jejum não é passar fome. //
Quando você come, a insulina sobe
e o corpo guarda energia. //
CORTE
PÓS-VÍDEO
-
""".trimStart()

    @Test fun formatoCompletoComSecoesVaziasEmTraco() {
        val r = RoteiroFormato.ler(completo)
        assertTrue(r.formatoNovo)
        assertEquals(listOf("STORY", "CHAMADO", "VÍDEO", "STORY DA NOITE"), trechos(r, Tipo.SECAO))
        assertEquals(3, trechos(r, Tipo.CORTE).size)
        assertTrue(trechos(r, Tipo.CORTE).all { it == RoteiroFormato.CORTE_ROTULO })
        // "-" = seção sem texto: aparece um traço discreto, sem erro
        assertEquals(listOf("—", "—", "—"), trechos(r, Tipo.VAZIO))
        assertFalse(r.texto.lines().any { it.trim() == "-" })
        // o "//" fica visível no fim de cada parágrafo; nenhum rótulo "Take N"
        assertTrue(r.texto.contains("VÍDEO\nJejum não é passar fome. //\nQuando você come, a insulina sobe\ne o corpo guarda energia. //\n"))
        assertFalse(r.texto.contains("Take"))
    }

    @Test fun paragrafosComBarrasSemEspacoExtra() {
        val r = RoteiroFormato.ler("VÍDEO\nPrimeiro take //\n\n\nSegundo take //\n")
        assertEquals("VÍDEO\nPrimeiro take //\nSegundo take //", r.texto)
        assertEquals(listOf("VÍDEO"), trechos(r, Tipo.SECAO))
        assertEquals(listOf(Tipo.SECAO), r.trechos.map { it.tipo }) // nada desenhado nos parágrafos
    }

    @Test fun soVideoComoHoje() {
        // Adendo do Dr. Caetano: por enquanto só existe VÍDEO; as outras seções vêm só com "-".
        val r = RoteiroFormato.ler("STORY\n-\nCORTE\nPRÉ-VÍDEO\n-\nCORTE\nVÍDEO\nTexto do take. //\nCORTE\nPÓS-VÍDEO\n-")
        assertTrue(r.formatoNovo)
        assertTrue(r.texto.contains("VÍDEO\nTexto do take. //\n"))
        assertTrue(r.texto.endsWith("STORY DA NOITE\n—"))
    }

    @Test fun variacoesSemAcentoECaixa() {
        val r = RoteiroFormato.ler("story\n-\ncorte\npre-video:\nOi\nCorte\nVideo\nA //\n--- CORTE ---\nPos Video\n-")
        assertEquals(listOf("STORY", "CHAMADO", "VÍDEO", "STORY DA NOITE"), trechos(r, Tipo.SECAO))
        assertEquals(3, trechos(r, Tipo.CORTE).size)
        assertTrue(r.texto.contains("Oi"))
        assertEquals("CHAMADO", RoteiroFormato.secao("  Pré Vídeo  "))
        assertEquals("STORY DA NOITE", RoteiroFormato.secao("PÓS-VÍDEO:"))
        assertEquals(null, RoteiroFormato.secao("Vídeo sobre o sono"))
        assertFalse(RoteiroFormato.isCorte("Corte de cabelo"))
    }

    @Test fun inicioParaVoltarAoTake() {
        val r = RoteiroFormato.ler(completo)
        val alvos = r.inicios.map { i -> r.texto.substring(i).lineSequence().first() }
        assertEquals(
            listOf("STORY", RoteiroFormato.CORTE_ROTULO, "CHAMADO", RoteiroFormato.CORTE_ROTULO, "VÍDEO", "Jejum não é passar fome. //", "Quando você come, a insulina sobe", RoteiroFormato.CORTE_ROTULO, "STORY DA NOITE"),
            alvos,
        )
        assertEquals(r.inicios.sorted(), r.inicios)
    }

    @Test fun takesComTextoDepoisDoUltimoMarcadorEMarcadorSozinho() {
        val r = RoteiroFormato.ler("VÍDEO\nUm\n//\n\nDois //\nTrês sem marca")
        assertEquals("VÍDEO\nUm\n//\nDois //\nTrês sem marca", r.texto)
        val alvos = r.inicios.map { i -> r.texto.substring(i).lineSequence().first() }
        assertEquals(listOf("VÍDEO", "Um", "Dois //", "Três sem marca"), alvos)
    }

    @Test fun videoSemMarcadorFicaComoTexto() {
        val r = RoteiroFormato.ler("VÍDEO\nTexto corrido\nsem barras")
        assertEquals(listOf(0), r.inicios) // só o título da seção
        assertEquals("VÍDEO\nTexto corrido\nsem barras", r.texto)
    }

    @Test fun formatoAntigoAbreComoAntes() {
        val antigo = "TAKE 1\nOlá! Vídeo sobre sono.\nCORTE\nTAKE 2\nfim // com barras no meio"
        val r = RoteiroFormato.ler(antigo)
        assertFalse(r.formatoNovo)
        assertEquals(antigo, r.texto) // texto intacto
        assertEquals(listOf("TAKE 1", "CORTE", "TAKE 2"), trechos(r, Tipo.MARCADOR_ANTIGO))
        assertEquals(3, r.inicios.size)
        // texto qualquer, vazio e com \r\n
        assertEquals("a\nb", RoteiroFormato.ler("a\r\nb").texto)
        assertEquals("", RoteiroFormato.ler("").texto)
        assertFalse(RoteiroFormato.ler("Olá\nVÍDEO\nx //").formatoNovo) // só vale se COMEÇA por uma seção
    }

    @Test fun trechosDentroDoTexto() {
        for (t in listOf(completo, "VÍDEO", "STORY\n", "VÍDEO\n//\n//", "CORTE")) {
            val r = RoteiroFormato.ler(t)
            r.trechos.forEach { assertTrue(it.inicio >= 0 && it.fim <= r.texto.length && it.fim > it.inicio) }
            r.inicios.forEach { assertTrue(it in 0..r.texto.length) }
        }
    }

    /** Exatamente o texto que o Painel grava (TP_EXEMPLO normalizado por tpValidar, 13/12/2026). */
    @Test fun exemploOficialDoPainel() {
        val painel = "STORY\n-\nCORTE\nPRÉ-VÍDEO\n-\nCORTE\nVÍDEO\n" +
            "Você sabia que o seu coração bate cerca de cem mil vezes por dia? //\n" +
            "Um estudo com mais de vinte mil pessoas mostrou que caminhar trinta minutos reduz o risco de infarto. //\n" +
            "Comece hoje: dez minutos depois do almoço já fazem diferença. //\n" +
            "CORTE\nPÓS-VÍDEO\n-\n"
        val r = RoteiroFormato.ler(painel)
        assertTrue(r.formatoNovo)
        assertEquals(listOf("—", "—", "—"), trechos(r, Tipo.VAZIO))
        assertTrue(r.texto.contains("VÍDEO\nVocê sabia que o seu coração bate cerca de cem mil vezes por dia? //\n" +
            "Um estudo com mais de vinte mil pessoas mostrou que caminhar trinta minutos reduz o risco de infarto. //\n" +
            "Comece hoje: dez minutos depois do almoço já fazem diferença. //\n"))
        assertFalse(r.texto.contains("Take"))
        // B volta ao começo de cada um dos 3 parágrafos
        assertEquals(3, r.inicios.count { r.texto.substring(it).lineSequence().first().endsWith("//") })
    }

    @Test fun titulosComparadosComoNoPainel() {
        // o Painel ignora acento, caixa e tudo que não é letra/dígito
        for (v in listOf("PRE_VIDEO", "pré vídeo", "Pre-Video:", "PRÉ-VÍDEO", "CHAMADO", "Chamado:", "chamado")) assertEquals(v, "CHAMADO", RoteiroFormato.secao(v))
        for (v in listOf("POS_VIDEO", "pós vídeo", "Pos-Video:", "PÓS-VÍDEO", "STORY DA NOITE", "Story da Noite:", "story-da-noite")) assertEquals(v, "STORY DA NOITE", RoteiroFormato.secao(v))
        assertEquals("STORY", RoteiroFormato.secao("Story:"))
        assertEquals(null, RoteiroFormato.secao("Chamado para a consulta"))
        assertEquals("VÍDEO", RoteiroFormato.secao("Video:"))
        assertEquals(null, RoteiroFormato.secao("PRE 2 VIDEO"))
        assertEquals(null, RoteiroFormato.secao("STORIES"))
        assertTrue(RoteiroFormato.isCorte("Corte:"))
        assertFalse(RoteiroFormato.isCorte("CORTE 2"))
    }

    /** Nomes novos (24/12/2026): CHAMADO e STORY DA NOITE; roteiro antigo (PRÉ/PÓS-VÍDEO) abre igual, já com os nomes novos. */
    @Test fun nomesNovosEAntigosDaoOMesmoResultado() {
        val novo = completo.replace("PRÉ-VÍDEO", "CHAMADO").replace("PÓS-VÍDEO", "STORY DA NOITE")
        val rNovo = RoteiroFormato.ler(novo)
        val rAntigo = RoteiroFormato.ler(completo)
        assertTrue(rNovo.formatoNovo)
        assertEquals(rAntigo.texto, rNovo.texto)
        assertEquals(rAntigo.trechos, rNovo.trechos)
        assertEquals(rAntigo.inicios, rNovo.inicios)
        assertFalse(rAntigo.texto.contains("PRÉ-VÍDEO") || rAntigo.texto.contains("PÓS-VÍDEO"))
        // começar por um dos nomes novos também é formato novo
        assertTrue(RoteiroFormato.isFormatoNovo("CHAMADO\n-"))
        assertTrue(RoteiroFormato.isFormatoNovo("Story da Noite\n-"))
        // mistura (um nome antigo e um novo) também funciona
        val misto = RoteiroFormato.ler("STORY\n-\nCORTE\nCHAMADO\n-\nCORTE\nVÍDEO\nA //\nCORTE\nPÓS-VÍDEO\n-")
        assertEquals(listOf("STORY", "CHAMADO", "VÍDEO", "STORY DA NOITE"), trechos(misto, Tipo.SECAO))
    }

    @Test fun avisoRespeitaRemoverAnimacoes() {
        assertTrue(Animacoes.ligadas(1f))
        assertTrue(Animacoes.ligadas(0.5f))
        assertTrue(Animacoes.ligadas(null))
        assertFalse(Animacoes.ligadas(0f))
    }
}
