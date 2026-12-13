package br.com.caetanomilani.telepromptert3.data

import android.content.Context
import br.com.caetanomilani.telepromptert3.controller.BindingMap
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

    fun saveSettings(s: PrompterSettings) {
        sp.edit()
            .putInt("fontSp", s.fontSp).putInt("marginPct", s.marginPct).putInt("speed", s.speed)
            .putBoolean("mirrorH", s.mirrorH).putBoolean("mirrorV", s.mirrorV)
            .putBoolean("guideOn", s.guideOn).putInt("guidePct", s.guidePct).putInt("countdown", s.countdown)
            .putBoolean("brightnessSystem", s.brightnessSystem).putInt("brightness", s.brightness)
            .putString("orientation", s.orientation.name).putBoolean("lockOnPlay", s.lockOnPlay)
            .putInt("zoneActive", s.zoneActive).putInt("zoneUpcoming", s.zoneUpcoming).putInt("zoneRead", s.zoneRead)
            .apply()
    }

    /** Velocidade ajustada pelo controle: gravada na hora (commit síncrono) como novo padrão. */
    fun saveSpeedNow(level: Int) { sp.edit().putInt("speed", level.coerceIn(1, 100)).commit() }

    /** Linha guia arrastada com o dedo: gravada na hora (commit síncrono) como nova posição padrão. */
    fun saveGuideNow(pct: Int) { sp.edit().putInt("guidePct", GuideMath.clampPct(pct)).commit() }

    /** Pinça na tela: letra/margem gravadas na hora (commit síncrono) como novo padrão. */
    fun saveFontNow(sp: Int) { this.sp.edit().putInt("fontSp", sp.coerceIn(24, 96)).commit() }
    fun saveMarginNow(pct: Int) { sp.edit().putInt("marginPct", pct.coerceIn(0, 35)).commit() }

    /** Gesto de espelho: gravado na hora (commit síncrono) como novo padrão. */
    fun saveMirrorNow(h: Boolean, v: Boolean) { sp.edit().putBoolean("mirrorH", h).putBoolean("mirrorV", v).commit() }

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
