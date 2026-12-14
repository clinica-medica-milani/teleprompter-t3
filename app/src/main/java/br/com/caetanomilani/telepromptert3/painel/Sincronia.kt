package br.com.caetanomilani.telepromptert3.painel

/** Quando consultar o Painel sozinho (o usuário nunca precisa tocar em nada; o ⟳ fica só de reserva). */
object Sincronia {
    /** Segundo plano, app fechado: a cada 15 min (o mínimo que o Android permite), só com internet. */
    const val WORKER_MINUTOS = 15L
    /** Com a tela inicial ou a do Painel aberta: a cada 2 min. */
    const val APP_ABERTO_MS = 2 * 60_000L
    /** Intervalo mínimo entre duas consultas automáticas (ao abrir, ao voltar para a frente, pelo push…). */
    const val MINIMO_MS = 30_000L

    /** Já dá para consultar de novo? (Relógio que voltou para trás também libera.) */
    fun deveConsultar(agora: Long, ultima: Long, minimo: Long = MINIMO_MS): Boolean = agora - ultima >= minimo || agora < ultima
}
