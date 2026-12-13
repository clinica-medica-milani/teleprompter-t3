package br.com.caetanomilani.telepromptert3.core

/**
 * Índice da tela principal (v0.4.1): cada roteiro é uma barra retrátil. Só UM aberto por vez.
 * O estado é só o id aberto (null = todos fechados).
 */
object Acordeao {
    /** Tocar na barra [id]: se já estava aberta, fecha; senão abre ela (e o que estava aberto fecha). */
    fun tocar(aberto: String?, id: String): String? = if (aberto == id) null else id

    fun estaAberto(aberto: String?, id: String): Boolean = aberto != null && aberto == id

    /** Depois de recarregar a lista: se o aberto sumiu (apagado), fica tudo fechado. */
    fun validar(aberto: String?, ids: Collection<String>): String? = aberto?.takeIf { it in ids }
}
