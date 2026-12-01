package com.ueslei.despertador

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Calendar
import java.util.Locale

/**
 * Servico em primeiro plano que toca o alarme, fala a saudacao e emenda a playlist.
 * Funciona com a tela bloqueada: foreground service + notificacao de tela cheia.
 */
class AlarmService : Service() {

    companion object {
        const val CHANNEL_ID = "alarme_despertador"
        const val NOTIF_ID = 1001
        const val ACTION_STOP = "com.ueslei.despertador.STOP"
        private const val TAG = "AlarmService"

        @Volatile
        var isRinging: Boolean = false
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { Prefs(this) }

    private var tonePlayer: MediaPlayer? = null
    private var musicPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var playlist: List<Uri> = emptyList()
    private var playlistIndex = 0

    private val alarmAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }

        if (isRinging) return START_STICKY
        isRinging = true

        startForeground(NOTIF_ID, buildNotification())
        acquireWakeLock()
        raiseAlarmVolume()
        startTone()

        // Abre a tela do alarme por cima do bloqueio.
        runCatching {
            startActivity(
                Intent(this, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        // Depois de alguns segundos de toque, a voz entra.
        handler.postDelayed({ speakGreeting() }, prefs.voiceDelaySeconds * 1000L)

        // Ja deixa o proximo dia agendado.
        if (prefs.repeatDaily && prefs.enabled) {
            AlarmScheduler.schedule(this, prefs.hour, prefs.minute)
        }

        return START_STICKY
    }

    // ---------------------------------------------------------------- toque

    private fun startTone() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return
        tonePlayer = MediaPlayer().apply {
            try {
                setAudioAttributes(alarmAttributes)
                setDataSource(this@AlarmService, uri)
                isLooping = true
                prepare()
                start()
            } catch (e: Exception) {
                Log.e(TAG, "falha ao tocar o toque de alarme", e)
            }
        }
    }

    private fun stopTone() {
        val player = tonePlayer ?: return
        runCatching {
            if (player.isPlaying) player.stop()
            player.release()
        }
        tonePlayer = null
    }

    // ------------------------------------------------------------------ voz

    private fun speakGreeting() {
        if (!isRinging) return
        stopTone()

        val texto = greetingText()
        tts = TextToSpeech(this) { status ->
            val engine = tts
            if (status != TextToSpeech.SUCCESS || engine == null) {
                handler.post { startPlaylistOrTone() }
                return@TextToSpeech
            }

            engine.language = Locale("pt", "BR")
            engine.setSpeechRate(0.95f)
            engine.setAudioAttributes(alarmAttributes)

            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    handler.post { startPlaylistOrTone() }
                }

                override fun onError(utteranceId: String?) {
                    handler.post { startPlaylistOrTone() }
                }
            })

            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
            }
            engine.speak(texto, TextToSpeech.QUEUE_FLUSH, params, "saudacao")
        }
    }

    private fun greetingText(): String {
        val now = Calendar.getInstance()
        val h = now.get(Calendar.HOUR_OF_DAY)
        val m = now.get(Calendar.MINUTE)
        val periodo = when (h) {
            in 0..4 -> "boa madrugada"
            in 5..11 -> "bom dia"
            in 12..17 -> "boa tarde"
            else -> "boa noite"
        }
        val minutos = if (m == 0) "em ponto" else "e $m"
        return "Olá ${prefs.userName}, $periodo. Agora são $h horas $minutos. " +
            "Hora de levantar. Bora, levanta mesmo."
    }

    // -------------------------------------------------------------- playlist

    private fun startPlaylistOrTone() {
        if (!isRinging) return
        val saved = prefs.songs.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
        if (saved.isEmpty()) {
            // Sem musicas escolhidas: volta pro toque padrao para nao ficar em silencio.
            startTone()
            return
        }
        playlist = saved.shuffled()
        playlistIndex = 0
        playTrack()
    }

    private fun playTrack() {
        if (!isRinging || playlist.isEmpty()) return

        musicPlayer?.let { runCatching { it.release() } }
        musicPlayer = MediaPlayer().apply {
            try {
                setAudioAttributes(alarmAttributes)
                setDataSource(this@AlarmService, playlist[playlistIndex % playlist.size])
                setOnCompletionListener {
                    playlistIndex++
                    // Ao fechar o ciclo, embaralha de novo para a ordem nunca repetir.
                    if (playlistIndex % playlist.size == 0) {
                        playlist = playlist.shuffled()
                    }
                    playTrack()
                }
                setOnErrorListener { _, _, _ ->
                    playlistIndex++
                    handler.post { playTrack() }
                    true
                }
                prepare()
                start()
            } catch (e: Exception) {
                Log.e(TAG, "falha ao tocar a faixa", e)
            }
        }
    }

    // ------------------------------------------------------------- utilidades

    private fun raiseAlarmVolume() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val atual = am.getStreamVolume(AudioManager.STREAM_ALARM)
        val minimoDesejado = (max * 0.85).toInt().coerceAtLeast(1)
        if (atual < minimoDesejado) {
            runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, minimoDesejado, 0) }
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        val lock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "despertador:alarme"
        )
        runCatching { lock.acquire(10 * 60 * 1000L) }
        wakeLock = lock
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Alarme",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notificacao do alarme tocando"
            setSound(null, null)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)

        val fullScreen = PendingIntent.getActivity(
            this,
            10,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Despertador")
            .setContentText("Hora de levantar, ${prefs.userName}")
            .setSmallIcon(R.drawable.ic_alarm_foreground)
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .build()
    }

    private fun stopEverything() {
        isRinging = false
        handler.removeCallbacksAndMessages(null)
        stopTone()
        musicPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        musicPlayer = null
        tts?.let { engine ->
            runCatching {
                engine.stop()
                engine.shutdown()
            }
        }
        tts = null
        wakeLock?.let { lock -> runCatching { if (lock.isHeld) lock.release() } }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRinging = false
        super.onDestroy()
    }
}
