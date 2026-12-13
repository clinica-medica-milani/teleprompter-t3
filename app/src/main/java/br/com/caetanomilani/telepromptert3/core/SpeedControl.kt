package br.com.caetanomilani.telepromptert3.core

/**
 * Ajuste de velocidade pelo controle remoto: calcula o novo nível e PERSISTE na hora
 * (vira a velocidade padrão dos próximos vídeos/sessões).
 */
object SpeedControl {
    const val STEP = 2

    /** Retorna o novo nível; chama [persist] imediatamente sempre que o nível mudar. */
    fun adjust(current: Int, up: Boolean, persist: (Int) -> Unit): Int {
        val next = SpeedMath.nextLevel(current, if (up) STEP else -STEP)
        if (next != current) persist(next)
        return next
    }
}
