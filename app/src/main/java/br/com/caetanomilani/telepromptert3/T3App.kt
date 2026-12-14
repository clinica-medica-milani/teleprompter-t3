package br.com.caetanomilani.telepromptert3

import android.app.Application
import br.com.caetanomilani.telepromptert3.painel.KeyVault
import br.com.caetanomilani.telepromptert3.painel.PainelPush
import br.com.caetanomilani.telepromptert3.painel.RoteirosWorker

/** v0.4.3: ao iniciar o processo (inclusive por um push com o app fechado), prepara o push e a consulta de 15 min. */
class T3App : Application() {
    override fun onCreate() {
        super.onCreate()
        PainelPush.iniciar(this)
        if (KeyVault(this).hasKey()) RoteirosWorker.agendar(this)
    }
}
