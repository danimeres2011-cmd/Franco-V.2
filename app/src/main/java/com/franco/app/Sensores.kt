package com.franco.app

import android.content.Context
import android.graphics.*
import android.hardware.*
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity

/** Centro de sensores: solo muestra lecturas reales de SensorManager. */
class SensoresActivity : ComponentActivity(), SensorEventListener {
    private class Ficha(val sensor: Sensor, val unidad: String, val texto: TextView, val grafica: Grafica) {
        var antes = 0L
        var pintado = 0L
        var hz = 0f
        var minimo = Float.MAX_VALUE
        var maximo = -Float.MAX_VALUE
    }

    private class Grafica(c: Context) : View(c) {
        private val datos = ArrayDeque<Float>()
        private val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tema.AZUL; strokeWidth = 3f }
        fun agregar(v: Float) { datos.addLast(v); if (datos.size > 80) datos.removeFirst(); invalidate() }
        override fun onDraw(c: Canvas) {
            if (datos.size < 2) return
            val min = datos.min()
            val rango = (datos.max() - min).coerceAtLeast(0.001f)
            val paso = width / 79f
            fun y(v: Float) = height - 4 - (v - min) / rango * (height - 8)
            for (i in 1 until datos.size) c.drawLine((i - 1) * paso, y(datos[i - 1]), i * paso, y(datos[i]), pincel)
        }
    }

    private val manager by lazy { getSystemService(SensorManager::class.java) }
    private val fichas = mutableMapOf<Int, Ficha>()

    private val csv = StringBuilder("tiempo_ns,sensor,x,y,z\n")
    private val exportar = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val ok = runCatching { contentResolver.openOutputStream(uri)!!.use { it.write(csv.toString().toByteArray()) } }.isSuccess
            Toast.makeText(this, if (ok) "CSV guardado" else "No se pudo guardar", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        fun linea(t: String) = TextView(this).apply { text = t; setTextColor(Tema.AZUL); textSize = 15f; setPadding(0, 16, 0, 4); lista.addView(this) }
        linea("STARK · CENTRO DE SENSORES")
        lista.addView(Button(this).apply { text = "Exportar lecturas CSV"; setOnClickListener { exportar.launch("Franco-sensores.csv") } })
        for ((tipo, nombre, unidad) in listOf(
            Triple(Sensor.TYPE_ACCELEROMETER, "Acelerómetro", "m/s²"),
            Triple(Sensor.TYPE_GYROSCOPE, "Giroscopio", "rad/s"),
            Triple(Sensor.TYPE_MAGNETIC_FIELD, "Magnetómetro", "µT"),
            Triple(Sensor.TYPE_ROTATION_VECTOR, "Brújula y orientación", "°"),
            Triple(Sensor.TYPE_LIGHT, "Luz ambiental", "lx"),
            Triple(Sensor.TYPE_PROXIMITY, "Proximidad", "cm"),
            Triple(Sensor.TYPE_PRESSURE, "Barómetro", "hPa"),
            Triple(Sensor.TYPE_AMBIENT_TEMPERATURE, "Temperatura ambiente", "°C"),
            Triple(Sensor.TYPE_RELATIVE_HUMIDITY, "Humedad", "%"))) {
            val texto = linea(nombre)
            val sensor = manager.getDefaultSensor(tipo)
            if (sensor == null) { texto.text = "$nombre: no disponible en este teléfono"; texto.setTextColor(Color.GRAY); continue }
            val grafica = Grafica(this)
            lista.addView(grafica, LinearLayout.LayoutParams(-1, 120))
            texto.text = "$nombre: esperando lectura…"
            texto.tag = nombre
            fichas[tipo] = Ficha(sensor, unidad, texto, grafica)
        }
        val camaras = getSystemService(CameraManager::class.java)
        val profundidad = runCatching { camaras.cameraIdList.any { id ->
            camaras.getCameraCharacteristics(id).get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT) == true } }.getOrNull()
        linea("Cámara de profundidad: " + when (profundidad) { true -> "declarada por el sistema"; false -> "no declarada por el sistema"; null -> "no se pudo comprobar" })
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); fitsSystemWindows = true; addView(lista) })
    }

    override fun onResume() {
        super.onResume()
        fichas.values.forEach { it.antes = 0L; manager.registerListener(this, it.sensor, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() { manager.unregisterListener(this); super.onPause() }

    override fun onSensorChanged(e: SensorEvent) {
        val f = fichas[e.sensor.type] ?: return
        if (f.antes > 0 && e.timestamp > f.antes) f.hz = 1e9f / (e.timestamp - f.antes)
        f.antes = e.timestamp
        val valores = if (e.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val m = FloatArray(9); val o = FloatArray(3)
            SensorManager.getRotationMatrixFromVector(m, e.values)
            SensorManager.getOrientation(m, o)
            floatArrayOf((Math.toDegrees(o[0].toDouble()).toFloat() + 360) % 360,
                Math.toDegrees(o[1].toDouble()).toFloat(), Math.toDegrees(o[2].toDouble()).toFloat())
        } else e.values.copyOf(if (e.values.size >= 3 && f.unidad in listOf("m/s²", "rad/s", "µT")) 3 else 1)
        f.grafica.agregar(valores[0])
        // La proximidad solo avisa al cambiar: se pinta siempre la primera lectura
        if (f.pintado != 0L && e.sensor.type != Sensor.TYPE_PROXIMITY && e.timestamp - f.pintado < 200_000_000) return
        f.pintado = e.timestamp
        f.minimo = minOf(f.minimo, valores[0]); f.maximo = maxOf(f.maximo, valores[0])
        if (csv.length < 500_000) csv.append("${e.timestamp},${f.texto.tag},${valores.joinToString(",")}\n")
        val campo = if (e.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) kotlin.math.sqrt(valores.fold(0f) { t, v -> t + v * v }) else 0f
        f.texto.setTextColor(if (campo > 80) Color.RED else Tema.AZUL)
        val extra = "\nmín ${f.minimo} · máx ${f.maximo}" + if (campo > 0) "\nDetector: ${campo.toInt()} µT" + (if (campo > 80) " · METAL O IMÁN CERCA" else "") else ""
        f.texto.text = "${f.texto.tag}: ${valores.joinToString("  ") { "%.2f".format(it) }} ${f.unidad}" +
            (if (f.hz > 0) " · %.0f Hz".format(f.hz) else "") + extra
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}
