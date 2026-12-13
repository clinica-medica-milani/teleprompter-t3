package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.TakeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeParserTest {
    @Test fun marcadoresMaiusculos() {
        listOf("TAKE 1", "  CENA 2", "CORTE", "BLOCO: abertura", "[TAKE 3]", "TAKE").forEach { assertTrue(it, TakeParser.isMarkerLine(it)) }
    }

    @Test fun marcadoresComNumeroEmQualquerCaixa() {
        listOf("Take 2", "cena 10", "Bloco3").forEach { assertTrue(it, TakeParser.isMarkerLine(it)) }
    }

    @Test fun frasesComunsNaoSaoMarcadas() {
        listOf("Cena bonita de se ver", "Takeshi chegou", "Corte de cabelo", "O TAKE 1 começa", "", "TAKES").forEach {
            assertFalse(it, TakeParser.isMarkerLine(it))
        }
    }

    @Test fun intervalosDasLinhas() {
        val txt = TakeParser.normalize("TAKE 1\r\nOlá\nTAKE 2\nfim\nCENA 3")
        val r = TakeParser.markerLineRanges(txt)
        assertEquals(3, r.size)
        assertEquals("TAKE 1", txt.substring(r[0].first, r[0].last + 1))
        assertEquals("TAKE 2", txt.substring(r[1].first, r[1].last + 1))
        assertEquals("CENA 3", txt.substring(r[2].first, r[2].last + 1))
    }

    @Test fun exemploTemTresTakes() {
        val body = br.com.caetanomilani.telepromptert3.data.ScriptStore.SAMPLE_BODY
        assertEquals(3, TakeParser.markerLineRanges(body).size)
    }
}
