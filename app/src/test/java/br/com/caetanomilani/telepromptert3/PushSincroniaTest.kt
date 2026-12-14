package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.painel.PushLogic
import br.com.caetanomilani.telepromptert3.painel.Sincronia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.3: atualização sempre automática (intervalos) e inscrições do aviso imediato (push). */
class PushSincroniaTest {

    @Test fun intervalosDaAtualizacaoAutomatica() {
        assertEquals(15L, Sincronia.WORKER_MINUTOS) // segundo plano: o mínimo do Android (antes era 1 h)
        assertEquals(120_000L, Sincronia.APP_ABERTO_MS) // com a tela aberta: a cada 2 min
        assertTrue(Sincronia.MINIMO_MS in 1..Sincronia.APP_ABERTO_MS)
    }

    @Test fun naoConsultaDuasVezesSeguidas() {
        val t = 1_000_000L
        assertTrue(Sincronia.deveConsultar(t, 0L)) // nunca consultou
        assertFalse(Sincronia.deveConsultar(t + 10_000, t)) // 10 s depois: não
        assertTrue(Sincronia.deveConsultar(t + 30_000, t)) // 30 s depois: sim
        assertTrue(Sincronia.deveConsultar(t + 5_000, t, minimo = 5_000)) // push: espera menor
        assertTrue(Sincronia.deveConsultar(t - 1, t)) // relógio voltou para trás: libera
    }

    @Test fun inscricoesNosTopicos() {
        val agora = 10L * PushLogic.REINSCREVER_MS
        // primeira vez: entra em todos
        PushLogic.plano(emptySet(), setOf("tp_b", "tp_a"), 0L, agora).let {
            assertEquals(listOf("tp_a", "tp_b"), it.assinar); assertTrue(it.cancelar.isEmpty())
        }
        // nada mudou e inscrição recente: nada a fazer (não chama o Google a cada consulta)
        assertTrue(PushLogic.plano(setOf("tp_a", "tp_b"), setOf("tp_a", "tp_b"), agora - 1000, agora).vazio)
        // equipe nova na chave e outra que saiu
        PushLogic.plano(setOf("tp_a", "tp_b"), setOf("tp_b", "tp_c"), agora - 1000, agora).let {
            assertEquals(listOf("tp_c"), it.assinar); assertEquals(listOf("tp_a"), it.cancelar)
        }
        // uma vez por dia refaz todas (garantia se o Google perdeu alguma)
        assertEquals(listOf("tp_a", "tp_b"), PushLogic.plano(setOf("tp_a", "tp_b"), setOf("tp_a", "tp_b"), agora - PushLogic.REINSCREVER_MS, agora).assinar)
        // Painel sem push (ou chave apagada): sai de todos
        PushLogic.plano(setOf("tp_a"), emptySet(), agora, agora).let {
            assertTrue(it.assinar.isEmpty()); assertEquals(listOf("tp_a"), it.cancelar)
        }
        assertTrue(PushLogic.plano(emptySet(), emptySet(), 0L, agora).vazio)
    }
}
