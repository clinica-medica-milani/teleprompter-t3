package br.com.caetanomilani.telepromptert3.core

import br.com.caetanomilani.telepromptert3.data.OrientationMode
import br.com.caetanomilani.telepromptert3.data.PrompterSettings
import br.com.caetanomilani.telepromptert3.painel.MiniJson

/**
 * Configuração do teleprompter: PADRÃO x ajuste de cada roteiro (v0.4.0).
 *
 * Regra:
 * - Todo roteiro (baixado do Painel ou criado à mão) nasce SEGUINDO O PADRÃO (não tem ajuste próprio).
 * - Ao ajustar um roteiro (Configurações dele, pinça, espelho, linha guia ou velocidade pelo controle durante a
 *   gravação dele), ele passa a ter a SUA configuração completa, que não muda quando o padrão ou outro roteiro muda.
 * - Mudar o padrão afeta só os roteiros que nunca foram ajustados.
 * - "Voltar ao padrão" apaga o ajuste do roteiro: ele volta a seguir o padrão (inclusive mudanças futuras).
 * - Migração da v0.3.x: a configuração que já existia (chaves antigas) É o padrão; nenhum roteiro começa ajustado.
 *
 * [id] null = a configuração PADRÃO.
 */
class ConfigRoteiro(
    private val kv: Armazem,
    private val lerPadrao: () -> PrompterSettings,
    private val gravarPadrao: (PrompterSettings, Boolean) -> Unit,
) {
    /** Armazenamento chave → texto (SharedPreferences no app; mapa nos testes). */
    interface Armazem {
        fun get(k: String): String?
        fun put(k: String, v: String, now: Boolean)
        fun remove(k: String)
    }

    fun ajuste(id: String): PrompterSettings? = kv.get(id)?.let { Codec.decode(it) }

    fun ajustado(id: String?): Boolean = id != null && ajuste(id) != null

    /** O que vale para o roteiro: o ajuste dele, se existir; senão o padrão de agora. */
    fun efetiva(id: String?): PrompterSettings = id?.let { ajuste(it) } ?: lerPadrao()

    /** Grava uma mudança feita no roteiro [id] (ele passa a ter configuração própria) ou no padrão (id null). */
    fun salvar(id: String?, s: PrompterSettings, now: Boolean = false) {
        val ok = s.sanitized()
        if (id == null) gravarPadrao(ok, now) else kv.put(id, Codec.encode(ok), now)
    }

    /** "Voltar ao padrão": o roteiro deixa de ter configuração própria. */
    fun voltarAoPadrao(id: String) = kv.remove(id)

    /** Roteiro apagado: esquece o ajuste dele também. */
    fun esquecer(id: String) = kv.remove(id)

    object Codec {
        fun encode(s: PrompterSettings): String = MiniJson.stringify(linkedMapOf(
            "fontSp" to s.fontSp, "marginPct" to s.marginPct, "speed" to s.speed, "mirrorH" to s.mirrorH, "mirrorV" to s.mirrorV,
            "guideOn" to s.guideOn, "guidePct" to s.guidePct, "countdown" to s.countdown,
            "brightnessSystem" to s.brightnessSystem, "brightness" to s.brightness, "orientation" to s.orientation.name,
            "lockOnPlay" to s.lockOnPlay, "zoneActive" to s.zoneActive, "zoneUpcoming" to s.zoneUpcoming, "zoneRead" to s.zoneRead,
        ))

        /** Campo ausente = valor de fábrica; texto ilegível = null (o roteiro volta a seguir o padrão). */
        fun decode(t: String): PrompterSettings? = try {
            val o = MiniJson.parseObject(t)
            val d = PrompterSettings()
            fun i(k: String, def: Int) = (o[k] as? Number)?.toInt() ?: def
            fun b(k: String, def: Boolean) = o[k] as? Boolean ?: def
            PrompterSettings(
                fontSp = i("fontSp", d.fontSp), marginPct = i("marginPct", d.marginPct), speed = i("speed", d.speed),
                mirrorH = b("mirrorH", d.mirrorH), mirrorV = b("mirrorV", d.mirrorV), guideOn = b("guideOn", d.guideOn),
                guidePct = i("guidePct", d.guidePct), countdown = i("countdown", d.countdown),
                brightnessSystem = b("brightnessSystem", d.brightnessSystem), brightness = i("brightness", d.brightness),
                orientation = OrientationMode.values().firstOrNull { it.name == o["orientation"] } ?: d.orientation,
                lockOnPlay = b("lockOnPlay", d.lockOnPlay), zoneActive = i("zoneActive", d.zoneActive),
                zoneUpcoming = i("zoneUpcoming", d.zoneUpcoming), zoneRead = i("zoneRead", d.zoneRead),
            ).sanitized()
        } catch (_: Exception) { null }
    }
}
