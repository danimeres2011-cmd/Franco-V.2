package com.franco.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import org.json.JSONArray
import org.json.JSONObject

/** Diseña en segundo plano y avisa al terminar. */
class TareaService : Service() {
    private var activas = 0

    override fun onBind(intent: Intent?) = null

    private fun aviso(titulo: String, texto: String, abrir: String?): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("tareas", "Tareas de Franco", NotificationManager.IMPORTANCE_DEFAULT))
        val destino = Intent(this, ConstructorActivity::class.java)
        if (abrir != null) destino.putExtra("abrir", abrir)
        val toque = PendingIntent.getActivity(this, abrir.hashCode(), destino,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "tareas").setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(titulo).setContentText(texto).setContentIntent(toque).setAutoCancel(true).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val pedido = intent?.getStringExtra("pedido").orEmpty()
        startForeground(1, aviso("Franco está trabajando", pedido, null), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        activas++
        Thread {
            var nombre: String? = null
            var fallo = "Sin respuesta"
            val clave = claveIA()
            var intento = 0
            while (nombre == null && intento < 3 && pedido.isNotBlank() && clave.isNotEmpty()) {
                intento++
                try {
                    val d = JSONObject(askAI(clave, "Eres ingeniero. Petición: $pedido. Modelo realista y detallado de 25 a 60 piezas. " +
                        "Devuelve solo JSON {nombre,descripcion,montaje,piezas:[{nombre,funcion,forma:caja|cilindro|esfera,eje:x|y|z,x,y,z,dx,dy,dz,material,color:#RRGGBB}]}. " +
                        "Medidas en mm, x y z es el centro, Z es arriba, suelo en z=0, dx dy dz son tamaños totales, las piezas deben tocarse. " +
                        "Materiales: acero, aluminio, cobre, madera, plástico, vidrio, goma.", json = true))
                    val piezas = d.getJSONArray("piezas")
                    require(piezas.length() in 1..60) { "Número de piezas no válido" }
                    for (i in 0 until piezas.length()) {
                        val p = piezas.getJSONObject(i)
                        for (k in listOf("x", "y", "z", "dx", "dy", "dz")) p.getDouble(k)
                    }
                    val prefs = getSharedPreferences("franco", MODE_PRIVATE)
                    val h = JSONArray(prefs.getString("disenos_ia", "[]")).put(d)
                    while (h.length() > 20) h.remove(0)
                    prefs.edit().putString("disenos_ia", h.toString()).apply()
                    nombre = d.optString("nombre", "Diseño")
                } catch (e: Exception) {
                    fallo = e.message ?: "Error"
                }
            }
            val listo = nombre
            android.os.Handler(mainLooper).post {
                val manager = getSystemService(NotificationManager::class.java)
                manager.notify(100 + startId, if (listo != null) aviso("Diseño terminado", listo + ". Toque para verlo.", listo)
                    else aviso("No pude terminar el diseño", if (clave.isEmpty()) "Falta la clave de IA" else fallo, null))
                activas--
                if (activas == 0) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }.start()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }
}
