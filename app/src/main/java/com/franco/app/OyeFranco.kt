package com.franco.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Palabra de activación. Solo escucha mientras la pantalla principal de Franco está visible. */
class OyeFranco(private val app: Context, private val decir: (String) -> Unit, private val orden: (String) -> Unit) : RecognitionListener {
    private val reloj = Handler(Looper.getMainLooper())
    private var oido: SpeechRecognizer? = null
    private var esperando = 0L

    fun iniciar() {
        parar()
        if (!app.getSharedPreferences("franco", 0).getBoolean("oye", false)) return
        if (app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(app)) { decir("Este móvil no tiene reconocimiento de voz."); return }
        oido = (if (SpeechRecognizer.isOnDeviceRecognitionAvailable(app)) SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
            else SpeechRecognizer.createSpeechRecognizer(app)).also { it.setRecognitionListener(this) }
        escuchar()
    }

    fun parar() { reloj.removeCallbacksAndMessages(null); oido?.destroy(); oido = null }

    private fun escuchar() {
        oido?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5))
    }

    private fun repetir(ms: Long) { reloj.removeCallbacksAndMessages(null); reloj.postDelayed({ escuchar() }, ms) }

    override fun onResults(r: Bundle) {
        val opciones = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val dicho = opciones.firstOrNull().orEmpty()
        // Revisa todas las alternativas y admite variantes parecidas
        val clave = Regex("\\b(oye|hey|ey|hola|oiga),? fran[ck]o\\b[,.]?\\s*(.*)", RegexOption.IGNORE_CASE)
        val m = opciones.firstNotNullOfOrNull { clave.find(it) }
        val ahora = System.currentTimeMillis()
        var pausa = 300L
        if (m != null) {
            val resto = m.groupValues[2].trim()
            if (resto.isEmpty()) { esperando = ahora + 10_000; decir("Dígame, señor."); pausa = 1800 }
            else { orden(resto); pausa = 5000 } // margen para no oírse a sí mismo
        } else if (ahora < esperando && dicho.isNotBlank()) { esperando = 0; orden(dicho); pausa = 5000 }
        repetir(pausa)
    }

    override fun onError(error: Int) {
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) return
        repetir(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 300 else 3000)
    }

    override fun onReadyForSpeech(p: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(v: Float) {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(b: Bundle?) {}
    override fun onEvent(t: Int, b: Bundle?) {}
}
