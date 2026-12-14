package br.com.caetanomilani.telepromptert3.painel

/**
 * v0.4.3 — Aviso imediato por push (Firebase Cloud Messaging), lógica pura (sem Android).
 *
 * A configuração NÃO fica dentro do APK: o Painel a manda junto da lista (`GET teleprompter` → "push"), só depois
 * de publicado. Assim o mesmo APK funciona sem push (só a consulta automática) e passa a receber o aviso imediato
 * sozinho quando o Painel publicar. O push não leva nenhum dado do roteiro: só "tem novidade, consulte a lista".
 * O celular entra em "tópicos" (um por equipe/espaço da chave); nada é enviado ao Painel (o app continua só com GET).
 */
data class PushConfig(val appId: String, val apiKey: String, val projectId: String, val topicos: List<String>) {
    /** Número do remetente (o 2º pedaço do appId "1:<número>:android:<hash>"). */
    val senderId: String get() = appId.split(':')[1]

    fun toMap(): Map<String, Any?> = linkedMapOf("appId" to appId, "apiKey" to apiKey, "projectId" to projectId, "topicos" to topicos)

    companion object {
        private val APP_ID = Regex("^1:[0-9]{6,20}:android:[0-9a-f]{6,40}$")
        private val API_KEY = Regex("^[A-Za-z0-9_-]{30,60}$")
        private val PROJECT = Regex("^[a-z][a-z0-9-]{4,40}$")
        val TOPICO = Regex("^tp_[a-z0-9]{8,64}$")
        const val MAX_TOPICOS = 50

        /** Configuração válida ou null (campos ausentes, formato estranho ou nenhum tópico). Tópicos repetidos/estranhos são ignorados. */
        fun fromMap(m: Map<String, Any?>?): PushConfig? {
            if (m == null) return null
            val appId = MiniJson.str(m, "appId").trim()
            val apiKey = MiniJson.str(m, "apiKey").trim()
            val projectId = MiniJson.str(m, "projectId").trim()
            if (!APP_ID.matches(appId) || !API_KEY.matches(apiKey) || !PROJECT.matches(projectId)) return null
            val topicos = MiniJson.asList(m["topicos"]).mapNotNull { it as? String }.map { it.trim() }
                .filter { TOPICO.matches(it) }.distinct().sorted().take(MAX_TOPICOS)
            if (topicos.isEmpty()) return null
            return PushConfig(appId, apiKey, projectId, topicos)
        }
    }
}

/** O que fazer com as inscrições nos tópicos a cada consulta da lista. */
object PushLogic {
    /** Refaz todas as inscrições uma vez por dia (o Google às vezes perde uma inscrição quando troca o token). */
    const val REINSCREVER_MS = 24 * 60 * 60_000L

    data class Plano(val assinar: List<String>, val cancelar: List<String>) {
        val vazio: Boolean get() = assinar.isEmpty() && cancelar.isEmpty()
    }

    /**
     * [inscritos] = tópicos em que o celular já entrou; [novos] = os que o Painel mandou agora (vazio = Painel sem push
     * ou chave apagada: sai de todos). [ultima] = hora da última inscrição completa.
     */
    fun plano(inscritos: Set<String>, novos: Set<String>, ultima: Long, agora: Long): Plano {
        val tudo = agora - ultima >= REINSCREVER_MS || agora < ultima
        val assinar = (if (tudo) novos else novos - inscritos).sorted()
        return Plano(assinar, (inscritos - novos).sorted())
    }
}
