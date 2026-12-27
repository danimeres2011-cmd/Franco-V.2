package com.franco.app

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.speech.tts.TextToSpeech

/** Mantiene «Oye Franco» activo fuera de la app, siempre con una notificación visible. */
class OyeService : Service() {
    companion object { var pendiente: String? = null } // en memoria: otras apps no pueden inyectar órdenes

    private var voz: TextToSpeech? = null
    private var oye: OyeFranco? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "parar") {
            getSharedPreferences("franco", 0).edit().putBoolean("oye", false).apply()
            stopSelf(); return START_NOT_STICKY
        }
        if (oye != null) return START_NOT_STICKY
        val canal = NotificationChannel("oye", "Oye Franco", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        val parar = PendingIntent.getService(this, 0, Intent(this, OyeService::class.java).setAction("parar"), PendingIntent.FLAG_IMMUTABLE)
        val aviso = Notification.Builder(this, "oye").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Franco está escuchando").setContentText("Diga «Oye Franco»")
            .addAction(Notification.Action.Builder(null, "Parar", parar).build()).build()
        val ok = runCatching { startForeground(7, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        voz = TextToSpeech(this) { voz?.language = java.util.Locale("es", "ES") }
        oye = OyeFranco(this, { voz?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "oye") }) { orden ->
            pendiente = orden
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }.also { it.iniciar() }
        return START_NOT_STICKY
    }

    override fun onDestroy() { oye?.parar(); oye = null; voz?.shutdown(); super.onDestroy() }
}
