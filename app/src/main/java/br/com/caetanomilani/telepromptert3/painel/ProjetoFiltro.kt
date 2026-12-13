package br.com.caetanomilani.telepromptert3.painel

/**
 * Quais projetos aparecem no app (v0.3.6): só os EM DESENVOLVIMENTO, que ainda precisam do teleprompter.
 *  - tipo de vídeo ("video"; tipo ausente/vazio = tratado como vídeo, API antiga);
 *  - aprovado != true (ainda não recebeu a aprovação do projeto);
 *  - temCru != true (o vídeo cru ainda não subiu).
 * Campo ausente (API antiga) = considerado em desenvolvimento: o projeto aparece e nada quebra.
 */
object ProjetoFiltro {
    fun emDesenvolvimento(p: PainelProjeto): Boolean {
        val tipo = p.tipo.trim().lowercase()
        val ehVideo = tipo.isEmpty() || tipo == "video"
        return ehVideo && p.aprovado != true && p.temCru != true
    }

    fun filtrar(lista: List<PainelProjeto>): List<PainelProjeto> = lista.filter(::emDesenvolvimento)

    const val VAZIO = "Nenhum projeto em desenvolvimento neste parceiro."
}

/** Como cada espaço (parceiro) aparece: apelido do usuário > nome real do painel > "Espaço N · id curto". */
object EspacoNome {
    fun label(id: String, index: Int, apelido: String?, nomeReal: String?): String = when {
        !apelido.isNullOrBlank() -> apelido.trim()
        !nomeReal.isNullOrBlank() -> nomeReal.trim()
        else -> (if (index >= 0) "Espaço " + (index + 1) else "Espaço") + " · " + shortId(id)
    }

    fun shortId(id: String): String = if (id.length <= 10) id else id.take(6) + "…" + id.takeLast(4)
}
