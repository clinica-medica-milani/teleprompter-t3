package br.com.caetanomilani.telepromptert3.data

import android.content.Context
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.core.ConfigRoteiro
import br.com.caetanomilani.telepromptert3.core.GuideMath
import br.com.caetanomilani.telepromptert3.core.SplitMath
import br.com.caetanomilani.telepromptert3.core.ZoneBrightness

enum class OrientationMode(val label: String) {
    FREE("Livre (sensor)"), PORTRAIT("Travar em pé"), LANDSCAPE("Travar deitado")
}

data class PrompterSettings(
    val fontSp: Int = 48,
    val marginPct: Int = 10,
    val speed: Int = 30,
    val mirrorH: Boolean = true,
    val mirrorV: Boolean = false,
    val guideOn: Boolean = true,
    val guidePct: Int = 35,
    val countdown: Int = 3,
    val brightnessSystem: Boolean = true,
    val brightness: Int = 80,
    val orientation: OrientationMode = OrientationMode.FREE,
    val lockOnPlay: Boolean = true,
    /** Brilho do texto na faixa da linha de leitura (40–100%). */
    val zoneActive: Int = ZoneBrightness.ACTIVE_DEFAULT,
    /** Brilho do texto ainda não lido, abaixo da linha guia (15–100%). */
    val zoneUpcoming: Int = ZoneBrightness.UPCOMING_DEFAULT,
    /** Brilho do texto já lido, acima da linha guia (10–100%). */
    val zoneRead: Int = ZoneBrightness.READ_DEFAULT,
) {
    fun sanitized() = copy(
        fontSp = fontSp.coerceIn(24, 96),
        marginPct = marginPct.coerceIn(0, 35),
        speed = speed.coerceIn(1, 100),
        guidePct = GuideMath.clampPct(guidePct),
        countdown = if (countdown in setOf(0, 3, 5)) countdown else 3,
        brightness = brightness.coerceIn(10, 100),
        zoneActive = ZoneBrightness.clampActive(zoneActive),
        zoneUpcoming = ZoneBrightness.clampUpcoming(zoneUpcoming),
        zoneRead = ZoneBrightness.clampRead(zoneRead),
    )
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("t3_prefs", Context.MODE_PRIVATE)
    private val rp = context.getSharedPreferences("t3_config_roteiros", Context.MODE_PRIVATE)

    /**
     * v0.4.0: configuração PADRÃO (as mesmas chaves de sempre — a configuração da v0.3.x vira o padrão sem migração)
     * + ajuste próprio de cada roteiro (arquivo separado, chave = id do roteiro). Ver core/ConfigRoteiro.
     */
    fun configs(): ConfigRoteiro = ConfigRoteiro(
        object : ConfigRoteiro.Armazem {
            override fun get(k: String): String? = rp.getString(k, null)
            override fun put(k: String, v: String, now: Boolean) { rp.edit().putString(k, v).let { if (now) it.commit() else it.apply() } }
            override fun remove(k: String) { rp.edit().remove(k).commit() }
        },
        { loadSettings() },
        { s, now -> saveSettings(s, now) },
    )
    private val bp = context.getSharedPreferences("t3_bindings", Context.MODE_PRIVATE)

    fun loadSettings(): PrompterSettings {
        val d = PrompterSettings()
        return PrompterSettings(
            fontSp = sp.getInt("fontSp", d.fontSp),
            marginPct = sp.getInt("marginPct", d.marginPct),
            speed = sp.getInt("speed", d.speed),
            mirrorH = sp.getBoolean("mirrorH", d.mirrorH),
            mirrorV = sp.getBoolean("mirrorV", d.mirrorV),
            guideOn = sp.getBoolean("guideOn", d.guideOn),
            guidePct = sp.getInt("guidePct", d.guidePct),
            countdown = sp.getInt("countdown", d.countdown),
            brightnessSystem = sp.getBoolean("brightnessSystem", d.brightnessSystem),
            brightness = sp.getInt("brightness", d.brightness),
            orientation = runCatching { OrientationMode.valueOf(sp.getString("orientation", d.orientation.name)!!) }.getOrDefault(d.orientation),
            lockOnPlay = sp.getBoolean("lockOnPlay", d.lockOnPlay),
            zoneActive = sp.getInt("zoneActive", d.zoneActive),
            zoneUpcoming = sp.getInt("zoneUpcoming", d.zoneUpcoming),
            zoneRead = sp.getInt("zoneRead", d.zoneRead),
        ).sanitized()
    }

    fun saveSettings(s: PrompterSettings, now: Boolean = false) {
        val e = sp.edit()
            .putInt("fontSp", s.fontSp).putInt("marginPct", s.marginPct).putInt("speed", s.speed)
            .putBoolean("mirrorH", s.mirrorH).putBoolean("mirrorV", s.mirrorV)
            .putBoolean("guideOn", s.guideOn).putInt("guidePct", s.guidePct).putInt("countdown", s.countdown)
            .putBoolean("brightnessSystem", s.brightnessSystem).putInt("brightness", s.brightness)
            .putString("orientation", s.orientation.name).putBoolean("lockOnPlay", s.lockOnPlay)
            .putInt("zoneActive", s.zoneActive).putInt("zoneUpcoming", s.zoneUpcoming).putInt("zoneRead", s.zoneRead)
        if (now) e.commit() else e.apply()
    }

    /** v0.4.2: roteiros marcados "Já gravei" (id → quando foi marcado). Ver core/Indice. */
    private val gp = context.getSharedPreferences("t3_gravados", Context.MODE_PRIVATE)
    fun loadGravados(): Map<String, Long> = gp.all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()
    fun saveGravados(m: Map<String, Long>) {
        val e = gp.edit().clear()
        m.forEach { (k, v) -> e.putLong(k, v) }
        e.commit()
    }

    /** Altura da prévia ao vivo na tela de Configurações (30–70%, padrão 60%). */
    fun loadPreviewSplit(): Int = SplitMath.clampPct(sp.getInt("previewSplitPct", SplitMath.DEFAULT_PCT))
    fun savePreviewSplitNow(pct: Int) { sp.edit().putInt("previewSplitPct", SplitMath.clampPct(pct)).commit() }

    fun loadBindings(): BindingMap = BindingMap.fromStrings { k -> if (bp.contains(k)) bp.getString(k, "") else null }

    fun saveBindings(m: BindingMap) {
        val e = bp.edit()
        m.toStrings().forEach { (k, v) -> e.putString(k, v) }
        e.apply()
    }

    fun resetBindings(): BindingMap {
        val d = BindingMap.defaults()
        bp.edit().clear().apply()
        saveBindings(d)
        return d
    }
}
