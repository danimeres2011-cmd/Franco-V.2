package com.franco.app

import android.content.Context
import android.graphics.*
import android.view.View

class Hud(c: Context) : View(c), android.hardware.SensorEventListener {
    private val sensors = c.getSystemService(android.hardware.SensorManager::class.java)
    private var roll = 0f
    private var shake = 0f
    private var lastAccel = FloatArray(3)
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, android.hardware.SensorManager.SENSOR_DELAY_UI) }
    }
    override fun onDetachedFromWindow() { sensors.unregisterListener(this); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) sensors.unregisterListener(this)
        else if (isAttachedToWindow) sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, android.hardware.SensorManager.SENSOR_DELAY_UI) }
    }
    override fun onSensorChanged(e: android.hardware.SensorEvent) {
        roll = Math.toDegrees(kotlin.math.atan2(e.values[0], e.values[1]).toDouble()).toFloat()
        val change = (0..2).sumOf { kotlin.math.abs(e.values[it] - lastAccel[it]).toDouble() }.toFloat()
        shake = shake * 0.8f + change * 0.2f
        lastAccel = e.values.clone()
    }
    override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
    var boxes: List<Pair<Rect, String>> = emptyList()
    var bones: List<Pair<PointF, PointF>> = emptyList()
    var target: Rect? = null
    private var fantasma: List<Pair<PointF, PointF>> = emptyList()
    private var visto = 0L
    var shape: Bitmap? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.CYAN; textSize = 40f }
    fun clear() { boxes = emptyList(); bones = emptyList(); fantasma = emptyList(); invalidate() }

    /** Muñeco con brillo; la cabeza se coloca sobre la línea de los hombros si se ve. */
    private fun muneco(c: Canvas, huesos: List<Pair<PointF, PointF>>, alfa: Int) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.color = Color.rgb(40, 140, 255)
        for ((grosor, a) in listOf(28f to alfa / 4, 14f to alfa / 2, 5f to alfa)) {
            p.strokeWidth = grosor; p.alpha = a
            for ((u, v) in huesos) c.drawLine(u.x, u.y, v.x, v.y, p)
            val (u, v) = huesos.first()
            val ancho = kotlin.math.abs(u.x - v.x)
            if (ancho > kotlin.math.abs(u.y - v.y)) c.drawCircle((u.x + v.x) / 2, (u.y + v.y) / 2 - ancho * 0.7f, ancho * 0.35f, p)
        }
        p.strokeCap = Paint.Cap.BUTT; p.alpha = 255; p.color = Tema.AZUL
    }

    override fun onDraw(c: Canvas) {
        val now = System.currentTimeMillis()
        val x = width / 2f; val y = height / 2f
        p.color = Tema.AZUL; p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.alpha = 150
        for (i in 0..2) c.drawArc(x - 56, y - 56, x + 56, y + 56, (now % 3600) / 10f + i * 120, 40f, false, p)
        c.drawCircle(x, y, 4f, p)
        p.alpha = 90
        for (i in 0 until 36) {
            val a = Math.toRadians(i * 10.0 - (now % 12000) * 0.03)
            val co = kotlin.math.cos(a).toFloat(); val si = kotlin.math.sin(a).toFloat()
            val from = if (i % 9 == 0) 76f else 86f
            c.drawLine(x + co * from, y + si * from, x + co * 96f, y + si * 96f, p)
        }
        p.strokeWidth = 3f; p.alpha = 180
        for ((ex, sx) in listOf(24f to 48f, width - 24f to -48f)) for ((ey, sy) in listOf(24f to 48f, height - 24f to -48f)) {
            c.drawLine(ex, ey, ex + sx, ey, p); c.drawLine(ex, ey, ex, ey + sy, p)
        }
        p.style = Paint.Style.FILL; p.textSize = 26f; p.letterSpacing = 0.3f
        c.drawText("STARK VISIÓN", 44f, 64f, p)
        p.letterSpacing = 0f
        val steady = shake < 0.6f
        p.color = if (steady) Color.rgb(90, 255, 180) else Color.rgb(255, 190, 60)
        c.drawText(if (steady) "● FIRME" else "● MOVIENDO", 44f, 104f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f
        if (kotlin.math.abs(roll) < 45) {
            p.color = if (kotlin.math.abs(roll) < 1.5f) Color.rgb(90, 255, 180) else Tema.AZUL
            c.save(); c.rotate(roll, x, y); c.drawLine(x - 200, y, x - 110, y, p); c.drawLine(x + 110, y, x + 200, y, p); c.restore()
        }
        p.color = Tema.AZUL
        p.textSize = 40f; p.style = Paint.Style.STROKE
        p.alpha = 255; p.strokeWidth = 4f
        for ((r, t) in boxes) {
            val l = minOf(r.width(), r.height()) * 0.2f
            for ((cx, dx) in listOf(r.left to l, r.right to -l)) for ((cy, dy) in listOf(r.top to l, r.bottom to -l)) {
                c.drawLine(cx.toFloat(), cy.toFloat(), cx + dx, cy.toFloat(), p)
                c.drawLine(cx.toFloat(), cy.toFloat(), cx.toFloat(), cy + dy, p)
            }
            p.style = Paint.Style.FILL; c.drawText(t, r.left.toFloat(), maxOf(50f, r.top - 12f), p); p.style = Paint.Style.STROKE
        }
        if (bones.isNotEmpty()) { fantasma = bones; visto = now; muneco(c, bones, 255) }
        else if (fantasma.isNotEmpty() && now - visto < 15_000) {
            // No es visión a través de paredes: es la última postura que vio la cámara
            muneco(c, fantasma, 90 + ((now / 8) % 90).toInt())
            p.style = Paint.Style.FILL; p.textSize = 30f
            c.drawText("ESTIMACIÓN · última posición hace ${(now - visto) / 1000} s", 44f, 150f, p)
        }
        p.style = Paint.Style.STROKE; p.color = Tema.AZUL; p.alpha = 255; p.strokeWidth = 4f; p.textSize = 40f
        target?.let { t ->
            val mask = shape
            if (mask != null) {
                p.alpha = 255; c.drawBitmap(mask, null, t, p)
                val beamY = t.top + (now % 900) / 900f * t.height()
                p.strokeWidth = 6f; c.drawLine(t.left.toFloat(), beamY, t.right.toFloat(), beamY, p)
                return@let
            }
            val step = maxOf(12, t.height() / 14)
            val shift = ((now / 6) % step).toInt()
            p.strokeWidth = 2f; p.alpha = 130
            var ly = t.top + shift
            while (ly < t.bottom) { c.drawLine(t.left.toFloat(), ly.toFloat(), t.right.toFloat(), ly.toFloat(), p); ly += step }
            val beam = t.top + (now % 900) / 900f * t.height()
            p.strokeWidth = 10f; p.alpha = 255; c.drawLine(t.left.toFloat(), beam, t.right.toFloat(), beam, p)
            c.drawRect(t, p)
            p.style = Paint.Style.FILL; c.drawText("ESCANEANDO…", t.left.toFloat(), t.bottom + 46f, p); p.style = Paint.Style.STROKE
        }
        postInvalidateOnAnimation()
    }
}
