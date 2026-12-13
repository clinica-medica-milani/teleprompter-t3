package br.com.caetanomilani.telepromptert3.core

import br.com.caetanomilani.telepromptert3.data.Script
import br.com.caetanomilani.telepromptert3.painel.CachedScript

/**
 * Seções do índice da tela principal (v0.4.2): "Do Painel", "Meus textos" e, no fim, "Gravados" (cinza).
 *
 * "Já gravei" tira o roteiro da lista e o põe em Gravados (o mais recente primeiro); "Voltar para a lista" desfaz.
 * O estado é um mapa id → quando foi marcado (guardado nas preferências). Um roteiro GRAVADO que recebe versão nova
 * no Painel CONTINUA em Gravados, mas com o aviso piscando (quem decide regravar é o Dr. Caetano).
 */
object Indice {

    sealed class Item {
        abstract val id: String
        data class DoPainel(val c: CachedScript) : Item() { override val id: String get() = c.scriptId }
        data class Texto(val s: Script) : Item() { override val id: String get() = s.id }
    }

    data class Secoes(val doPainel: List<CachedScript>, val meusTextos: List<Script>, val gravados: List<Item>) {
        val ids: List<String> get() = doPainel.map { it.scriptId } + meusTextos.map { it.id } + gravados.map { it.id }
    }

    fun marcarGravado(m: Map<String, Long>, id: String, agora: Long): Map<String, Long> = m + (id to agora)

    fun voltarParaLista(m: Map<String, Long>, id: String): Map<String, Long> = m - id

    /** Esquece marcas de roteiros que não existem mais (apagados). */
    fun limpar(m: Map<String, Long>, idsExistentes: Collection<String>): Map<String, Long> = m.filterKeys { it in idsExistentes }

    /**
     * @param painel cópias baixadas do Painel; @param textos textos à mão (já na ordem de exibição);
     * @param gravados id → quando foi marcado.
     * Do Painel: desatualizados primeiro, depois o baixado mais recente. Meus textos: ordem recebida.
     * Gravados: marcado mais recentemente primeiro.
     */
    fun montar(painel: List<CachedScript>, textos: List<Script>, gravados: Map<String, Long>): Secoes {
        val (pg, pl) = painel.partition { gravados.containsKey(it.scriptId) }
        val (tg, tl) = textos.partition { gravados.containsKey(it.id) }
        val doPainel = pl.sortedWith(compareByDescending<CachedScript> { it.desatualizado }.thenByDescending { it.baixadoEm })
        val grav = (pg.map { Item.DoPainel(it) } + tg.map { Item.Texto(it) }).sortedByDescending { gravados[it.id] ?: 0L }
        return Secoes(doPainel, tl, grav)
    }
}
