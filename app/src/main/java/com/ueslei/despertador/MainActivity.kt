package com.ueslei.despertador

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var timePicker: TimePicker
    private lateinit var swAtivo: SwitchCompat
    private lateinit var swDiario: SwitchCompat
    private lateinit var swConta: SwitchCompat
    private lateinit var edtNome: EditText
    private lateinit var edtAtraso: EditText
    private lateinit var txtMusicas: TextView
    private lateinit var txtStatus: TextView

    private val escolherMusicas = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNullOrEmpty()) return@registerForActivityResult
        uris.forEach { uri ->
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        prefs.songs = uris.map { it.toString() }
        atualizarMusicas()
        Toast.makeText(this, "${uris.size} música(s) salvas", Toast.LENGTH_SHORT).show()
    }

    private val pedirNotificacao = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* nada a fazer: a tela mostra o estado */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        timePicker = findViewById(R.id.timePicker)
        swAtivo = findViewById(R.id.swAtivo)
        swDiario = findViewById(R.id.swDiario)
        swConta = findViewById(R.id.swConta)
        edtNome = findViewById(R.id.edtNome)
        edtAtraso = findViewById(R.id.edtAtraso)
        txtMusicas = findViewById(R.id.txtMusicas)
        txtStatus = findViewById(R.id.txtStatus)

        timePicker.setIs24HourView(true)
        timePicker.hour = prefs.hour
        timePicker.minute = prefs.minute
        swAtivo.isChecked = prefs.enabled
        swDiario.isChecked = prefs.repeatDaily
        swConta.isChecked = prefs.mathChallenge
        edtNome.setText(prefs.userName)
        edtAtraso.setText(prefs.voiceDelaySeconds.toString())
        atualizarMusicas()
        atualizarStatus()

        findViewById<Button>(R.id.btnMusicas).setOnClickListener {
            escolherMusicas.launch(arrayOf("audio/*"))
        }
        findViewById<Button>(R.id.btnSalvar).setOnClickListener { salvar() }
        findViewById<Button>(R.id.btnTeste).setOnClickListener { testar() }
        findViewById<Button>(R.id.btnPermAlarme).setOnClickListener { abrirAlarmesExatos() }
        findViewById<Button>(R.id.btnPermBateria).setOnClickListener { abrirBateria() }
        findViewById<Button>(R.id.btnPermApp).setOnClickListener { abrirAjustesDoApp() }

        pedirNotificacaoSePreciso()
    }

    override fun onResume() {
        super.onResume()
        atualizarStatus()
    }

    private fun lerCampos() {
        prefs.userName = edtNome.text.toString().trim().ifEmpty { "você" }
        prefs.voiceDelaySeconds =
            edtAtraso.text.toString().trim().toIntOrNull()?.coerceIn(0, 300) ?: 12
        prefs.mathChallenge = swConta.isChecked
    }

    private fun salvar() {
        lerCampos()
        prefs.hour = timePicker.hour
        prefs.minute = timePicker.minute
        prefs.repeatDaily = swDiario.isChecked
        prefs.enabled = swAtivo.isChecked

        if (!prefs.enabled) {
            AlarmScheduler.cancel(this)
            Toast.makeText(this, "Alarme desligado", Toast.LENGTH_SHORT).show()
            atualizarStatus()
            return
        }

        if (!AlarmScheduler.canScheduleExact(this)) {
            Toast.makeText(this, "Falta permitir alarmes exatos (botão 1)", Toast.LENGTH_LONG).show()
            abrirAlarmesExatos()
            return
        }

        val quando = AlarmScheduler.schedule(this, prefs.hour, prefs.minute)
        val fmt = SimpleDateFormat("dd/MM 'às' HH:mm", Locale("pt", "BR"))
        Toast.makeText(this, "Agendado para ${fmt.format(Date(quando))}", Toast.LENGTH_LONG).show()
        atualizarStatus()
    }

    /** Dispara o alarme em 10 segundos, para testar sem esperar o horario. */
    private fun testar() {
        if (!AlarmScheduler.canScheduleExact(this)) {
            abrirAlarmesExatos()
            return
        }
        lerCampos()

        val am = getSystemService(AlarmManager::class.java)
        val disparo = PendingIntent.getBroadcast(
            this,
            AlarmScheduler.REQUEST_CODE + 50,
            Intent(this, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val mostrar = PendingIntent.getActivity(
            this,
            AlarmScheduler.REQUEST_CODE + 51,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val quando = System.currentTimeMillis() + 10_000L
        am.setAlarmClock(AlarmManager.AlarmClockInfo(quando, mostrar), disparo)
        Toast.makeText(
            this,
            "Vai tocar em 10s. Bloqueie a tela agora para testar de verdade.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun atualizarMusicas() {
        val n = prefs.songs.size
        txtMusicas.text = if (n == 0) {
            "Nenhuma música escolhida — vai tocar o toque padrão de alarme"
        } else {
            "$n música(s) na playlist, tocadas em ordem aleatória"
        }
    }

    private fun atualizarStatus() {
        txtStatus.text = if (prefs.enabled) {
            val fmt = SimpleDateFormat("dd/MM 'às' HH:mm", Locale("pt", "BR"))
            val quando = AlarmScheduler.nextTriggerAt(prefs.hour, prefs.minute)
            "Alarme ativo — próximo toque ${fmt.format(Date(quando))}"
        } else {
            "Alarme desligado"
        }
    }

    // ----------------------------------------------------------- permissoes

    private fun pedirNotificacaoSePreciso() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val concedida = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!concedida) pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun abrirAlarmesExatos() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Toast.makeText(this, "Nesta versão do Android já está liberado", Toast.LENGTH_SHORT).show()
            return
        }
        if (AlarmScheduler.canScheduleExact(this)) {
            Toast.makeText(this, "Já está permitido", Toast.LENGTH_SHORT).show()
            return
        }
        abrir(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:$packageName"))
        )
    }

    private fun abrirBateria() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "Já está liberado da economia de bateria", Toast.LENGTH_SHORT).show()
            return
        }
        abrir(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(Uri.parse("package:$packageName"))
        )
    }

    private fun abrirAjustesDoApp() {
        abrir(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$packageName"))
        )
    }

    private fun abrir(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Abra os ajustes do app manualmente", Toast.LENGTH_LONG).show()
        }
    }
}
