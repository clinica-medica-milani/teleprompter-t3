package br.com.caetanomilani.telepromptert3.controller

import kotlin.math.abs

/** Ações que o controle Bluetooth pode disparar durante a gravação. */
enum class PrompterAction(val label: String, val repeatable: Boolean) {
    PLAY_PAUSE("Play / Pausa", false),
    SPEED_UP("Acelerar", true),
    SPEED_DOWN("Desacelerar", true),
    FORWARD("Avançar texto", true),
    BACKWARD("Voltar texto", true),
    RESTART("Voltar ao início (take / roteiro)", false),
    TOGGLE_PANEL("Abrir / fechar Configurações", false),
}

/** Códigos de eixo do Android (iguais a MotionEvent.AXIS_*). */
object Axes {
    const val AXIS_X = 0
    const val AXIS_Y = 1
    const val AXIS_HAT_X = 15
    const val AXIS_HAT_Y = 16
    const val DEAD_ZONE = 0.5f
    val SUPPORTED = intArrayOf(AXIS_HAT_X, AXIS_HAT_Y, AXIS_X, AXIS_Y)

    fun name(axis: Int): String = when (axis) {
        AXIS_X -> "AXIS_X"; AXIS_Y -> "AXIS_Y"; AXIS_HAT_X -> "AXIS_HAT_X"; AXIS_HAT_Y -> "AXIS_HAT_Y"
        else -> "EIXO $axis"
    }

    fun directionLabel(axis: Int, direction: Int): String = when (axis) {
        AXIS_Y, AXIS_HAT_Y -> if (direction < 0) "CIMA" else "BAIXO"
        else -> if (direction < 0) "ESQUERDA" else "DIREITA"
    }

    /** -1, 0 ou +1 conforme a zona morta. */
    fun direction(value: Float, deadZone: Float = DEAD_ZONE): Int =
        if (value >= deadZone) 1 else if (value <= -deadZone) -1 else 0
}

/** Nomes legíveis das teclas mais comuns (sem depender do Android, para testes). */
object KeyNames {
    private val names = mapOf(
        4 to "VOLTAR (BACK)", 19 to "DPAD CIMA", 20 to "DPAD BAIXO", 21 to "DPAD ESQUERDA", 22 to "DPAD DIREITA",
        23 to "DPAD CENTRO", 24 to "VOLUME +", 25 to "VOLUME −", 62 to "ESPAÇO", 66 to "ENTER", 82 to "MENU",
        85 to "MÍDIA PLAY/PAUSA", 87 to "MÍDIA PRÓXIMA", 88 to "MÍDIA ANTERIOR", 126 to "MÍDIA PLAY", 127 to "MÍDIA PAUSA",
        96 to "BOTÃO A (OK)", 97 to "BOTÃO B", 98 to "BOTÃO C", 99 to "BOTÃO X", 100 to "BOTÃO Y", 101 to "BOTÃO Z",
        102 to "BOTÃO L1", 103 to "BOTÃO R1", 104 to "BOTÃO L2", 105 to "BOTÃO R2", 106 to "BOTÃO L3", 107 to "BOTÃO R3",
        108 to "BOTÃO START", 109 to "BOTÃO SELECT", 110 to "BOTÃO MODE",
    )
    fun name(keyCode: Int, scanCode: Int = 0): String =
        names[keyCode] ?: if (keyCode == 0) "Tecla scan $scanCode" else "Tecla $keyCode"
}

/** Mapeamento unificado: um botão (tecla) ou uma direção de eixo do joystick. */
sealed class ControllerBinding {
    data class KeyBinding(val keyCode: Int, val scanCode: Int) : ControllerBinding() {
        fun matches(code: Int, scan: Int): Boolean =
            if (keyCode != 0 && code != 0) keyCode == code else scanCode != 0 && scanCode == scan
    }

    data class AxisBinding(val axis: Int, val direction: Int) : ControllerBinding() {
        init { require(direction == 1 || direction == -1) { "direção deve ser -1 ou +1" } }
        fun matches(ax: Int, dir: Int): Boolean = axis == ax && direction == dir
    }

    fun serialize(): String = when (this) {
        is KeyBinding -> "K:$keyCode:$scanCode"
        is AxisBinding -> "A:$axis:$direction"
    }

    fun describe(): String = when (this) {
        is KeyBinding -> KeyNames.name(keyCode, scanCode) + "  ($keyCode / $scanCode)"
        is AxisBinding -> "Joystick " + Axes.directionLabel(axis, direction) + "  (" + Axes.name(axis) + " " + (if (direction > 0) "+1" else "-1") + ")"
    }

    /** Mesmo botão/direção física (para evitar duplicidade). */
    fun sameInput(other: ControllerBinding): Boolean = when {
        this is KeyBinding && other is KeyBinding -> matches(other.keyCode, other.scanCode)
        this is AxisBinding && other is AxisBinding -> matches(other.axis, other.direction)
        else -> false
    }

    companion object {
        fun parse(s: String?): ControllerBinding? {
            if (s.isNullOrBlank()) return null
            val p = s.split(':')
            if (p.size != 3) return null
            val a = p[1].toIntOrNull() ?: return null
            val b = p[2].toIntOrNull() ?: return null
            return when (p[0]) {
                "K" -> KeyBinding(a, b)
                "A" -> if (b == 1 || b == -1) AxisBinding(a, b) else null
                else -> null
            }
        }

        fun fromAxisValue(axis: Int, value: Float, deadZone: Float = Axes.DEAD_ZONE): AxisBinding? {
            val d = Axes.direction(value, deadZone)
            return if (d == 0 || abs(value) < deadZone) null else AxisBinding(axis, d)
        }
    }
}

/** Mapa ação → botão/eixo, sem duplicidades. */
class BindingMap(initial: Map<PrompterAction, ControllerBinding?> = emptyMap()) {
    private val map = LinkedHashMap<PrompterAction, ControllerBinding?>().apply {
        PrompterAction.values().forEach { put(it, initial[it]) }
    }

    operator fun get(action: PrompterAction): ControllerBinding? = map[action]

    fun actionForKey(keyCode: Int, scanCode: Int): PrompterAction? =
        map.entries.firstOrNull { (_, b) -> b is ControllerBinding.KeyBinding && b.matches(keyCode, scanCode) }?.key

    fun actionForAxis(axis: Int, direction: Int): PrompterAction? =
        if (direction == 0) null
        else map.entries.firstOrNull { (_, b) -> b is ControllerBinding.AxisBinding && b.matches(axis, direction) }?.key

    /**
     * Igual a [actionForKey], mas teclas "universais" de confirmar/mídia (DPAD centro, Enter, Espaço,
     * Play/Pausa de mídia) viram Play/Pausa quando não estão calibradas para outra ação.
     */
    fun actionForKeyOrFallback(keyCode: Int, scanCode: Int): PrompterAction? =
        actionForKey(keyCode, scanCode) ?: if (keyCode in PLAY_FALLBACK_KEYS) PrompterAction.PLAY_PAUSE else null

    /** Atribui e retorna a ação que perdeu esse mesmo botão (ou null). */
    fun assign(action: PrompterAction, binding: ControllerBinding?): PrompterAction? {
        var lost: PrompterAction? = null
        if (binding != null) {
            for ((a, b) in map.entries) {
                if (a != action && b != null && b.sameInput(binding)) { lost = a }
            }
            lost?.let { map[it] = null }
        }
        map[action] = binding
        return lost
    }

    fun snapshot(): Map<PrompterAction, ControllerBinding?> = LinkedHashMap(map)

    fun toStrings(): Map<String, String> = map.entries.associate { (a, b) -> a.name to (b?.serialize() ?: "") }

    companion object {
        const val KEY_BUTTON_A = 96
        const val KEY_BUTTON_B = 97
        const val KEY_BUTTON_SELECT = 109
        /** DPAD_CENTER, ENTER, SPACE, MEDIA_PLAY_PAUSE, MEDIA_PLAY, MEDIA_PAUSE, NUMPAD_ENTER. */
        val PLAY_FALLBACK_KEYS = setOf(23, 66, 62, 85, 126, 127, 160)

        /** Padrão real capturado no Galaxy S22+ com o controle "Desview Mouse" (07d7:0000). */
        fun defaults(): BindingMap = BindingMap(
            mapOf(
                PrompterAction.PLAY_PAUSE to ControllerBinding.KeyBinding(KEY_BUTTON_A, 304),
                PrompterAction.SPEED_UP to ControllerBinding.AxisBinding(Axes.AXIS_HAT_Y, -1),
                PrompterAction.SPEED_DOWN to ControllerBinding.AxisBinding(Axes.AXIS_HAT_Y, 1),
                PrompterAction.FORWARD to ControllerBinding.AxisBinding(Axes.AXIS_HAT_X, 1),
                PrompterAction.BACKWARD to ControllerBinding.AxisBinding(Axes.AXIS_HAT_X, -1),
                PrompterAction.RESTART to ControllerBinding.KeyBinding(KEY_BUTTON_B, 305),
                PrompterAction.TOGGLE_PANEL to ControllerBinding.KeyBinding(KEY_BUTTON_SELECT, 314),
            )
        )

        /** Lê do armazenamento; ação nunca salva usa o padrão; salva vazia = sem botão. */
        fun fromStrings(get: (String) -> String?): BindingMap {
            val def = defaults()
            val m = PrompterAction.values().associateWith { a ->
                val raw = get(a.name)
                if (raw == null) def[a] else ControllerBinding.parse(raw)
            }
            return BindingMap(m)
        }
    }
}

/** Detecta "apertou/soltou" em eixos analógicos/HAT, com zona morta. */
class AxisTracker(private val deadZone: Float = Axes.DEAD_ZONE) {
    data class Change(val axis: Int, val previous: Int, val current: Int)
    private val state = HashMap<Int, Int>()

    fun update(axis: Int, value: Float): Change? {
        val dir = Axes.direction(value, deadZone)
        val prev = state[axis] ?: 0
        if (dir == prev) return null
        state[axis] = dir
        return Change(axis, prev, dir)
    }

    fun reset() = state.clear()
}
