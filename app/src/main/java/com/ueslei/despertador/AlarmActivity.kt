package com.ueslei.despertador

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/** Tela que aparece por cima do bloqueio quando o alarme toca. */
class AlarmActivity : AppCompatActivity() {

    private var resposta = 0
    private var exigirConta = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mostrarSobreBloqueio()
        setContentView(R.layout.activity_alarm)

        val prefs = Prefs(this)
        exigirConta = prefs.mathChallenge

        val txtHora = findViewById<TextView>(R.id.txtHora)
        val txtSaudacao = findViewById<TextView>(R.id.txtSaudacao)
        val txtConta = findViewById<TextView>(R.id.txtConta)
        val edtResposta = findViewById<EditText>(R.id.edtResposta)
        val btnDesligar = findViewById<Button>(R.id.btnDesligar)
        val txtAviso = findViewById<TextView>(R.id.txtAviso)

        txtHora.text = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date())
        txtSaudacao.text = "${saudacao()}, ${prefs.userName}"

        if (exigirConta) {
            val a = Random.nextInt(11, 29)
            val b = Random.nextInt(3, 9)
            resposta = a * b
            txtConta.text = "Quanto é $a x $b ?"
            txtConta.visibility = View.VISIBLE
            edtResposta.visibility = View.VISIBLE
        }

        btnDesligar.setOnClickListener {
            if (exigirConta) {
                val digitado = edtResposta.text.toString().trim().toIntOrNull()
                if (digitado != resposta) {
                    txtAviso.text = "Resposta errada. Tenta de novo."
                    edtResposta.setText("")
                    return@setOnClickListener
                }
            }
            desligar()
        }
    }

    private fun saudacao(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 0..4 -> "Boa madrugada"
        in 5..11 -> "Bom dia"
        in 12..17 -> "Boa tarde"
        else -> "Boa noite"
    }

    private fun desligar() {
        startService(
            Intent(this, AlarmService::class.java).setAction(AlarmService.ACTION_STOP)
        )
        finish()
    }

    private fun mostrarSobreBloqueio() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** O botao voltar nao fecha o alarme: tem que desligar de verdade. */
    @Suppress("DEPRECATION", "MissingSuperCall")
    override fun onBackPressed() {
        // ignorado de proposito
    }
}
