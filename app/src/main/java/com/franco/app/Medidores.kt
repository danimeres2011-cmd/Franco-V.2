package com.franco.app

import android.app.ActivityManager
import android.content.Context
import android.graphics.*
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.view.View

// Panel con datos reales del móvil: batería, memoria, almacenamiento y red.
class Medidores(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var valores = listOf(0, 0, 0)
    private var red = false
    private var leido = 0L

    private fun leer() {
        val bateria = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val memoria = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memoria)
        val disco = context.filesDir
        valores = listOf(bateria, (100 - memoria.availMem * 100 / memoria.totalMem).toInt(), (100 - disco.usableSpace * 100 / disco.totalSpace).toInt())
        red = context.getSystemService(ConnectivityManager::class.java).activeNetwork != null
    }

    override fun onDraw(c: Canvas) {
        val ahora = System.currentTimeMillis()
        if (ahora - leido > 5000) { leido = ahora; runCatching { leer() } }
        val paso = width / 4f
        val r = height * 0.32f
        val y = height * 0.44f
        p.textAlign = Paint.Align.CENTER
        listOf("BATERÍA", "MEMORIA", "DISCO", "RED").forEachIndexed { i, nombre ->
            val x = paso * i + paso / 2
            val valor = if (i < 3) valores[i] else if (red) 100 else 0
            p.style = Paint.Style.STROKE; p.strokeWidth = 6f
            p.color = Tema.LINEA; c.drawArc(x - r, y - r, x + r, y + r, 135f, 270f, false, p)
            p.color = Tema.AZUL; c.drawArc(x - r, y - r, x + r, y + r, 135f, 2.7f * valor, false, p)
            p.style = Paint.Style.FILL; p.textSize = height * 0.17f; p.color = Color.WHITE
            c.drawText(if (i < 3) "$valor%" else if (red) "SÍ" else "NO", x, y + p.textSize / 3, p)
            p.textSize = height * 0.13f; p.color = Tema.TENUE
            c.drawText(nombre, x, height - 4f, p)
        }
        postInvalidateDelayed(5000)
    }
}
