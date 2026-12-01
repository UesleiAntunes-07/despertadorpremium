package com.ueslei.despertador

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Reagenda o alarme depois de reiniciar o telefone ou atualizar o app. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        if (prefs.enabled) {
            AlarmScheduler.schedule(context, prefs.hour, prefs.minute)
        }
    }
}
