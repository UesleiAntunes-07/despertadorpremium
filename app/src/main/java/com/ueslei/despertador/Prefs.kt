package com.ueslei.despertador

import android.content.Context

/** Ajustes salvos do despertador. Instancie com o contexto: Prefs(context). */
class Prefs(context: Context) {

    private val p = context.applicationContext
        .getSharedPreferences("despertador_prefs", Context.MODE_PRIVATE)

    var hour: Int
        get() = p.getInt("hour", 6)
        set(v) = p.edit().putInt("hour", v).apply()

    var minute: Int
        get() = p.getInt("minute", 30)
        set(v) = p.edit().putInt("minute", v).apply()

    var enabled: Boolean
        get() = p.getBoolean("enabled", false)
        set(v) = p.edit().putBoolean("enabled", v).apply()

    var userName: String
        get() = p.getString("name", "Ueslei") ?: "Ueslei"
        set(v) = p.edit().putString("name", v).apply()

    /** Segundos de toque antes da voz entrar. */
    var voiceDelaySeconds: Int
        get() = p.getInt("voice_delay", 12)
        set(v) = p.edit().putInt("voice_delay", v).apply()

    var mathChallenge: Boolean
        get() = p.getBoolean("math_challenge", true)
        set(v) = p.edit().putBoolean("math_challenge", v).apply()

    var repeatDaily: Boolean
        get() = p.getBoolean("repeat_daily", true)
        set(v) = p.edit().putBoolean("repeat_daily", v).apply()

    /** URIs das musicas escolhidas pelo usuario. */
    var songs: List<String>
        get() = p.getString("songs", "")
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(v) = p.edit().putString("songs", v.joinToString("\n")).apply()
}
