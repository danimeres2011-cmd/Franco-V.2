package com.franco.app

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.BatteryManager
import android.os.Bundle
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.*
import androidx.activity.ComponentActivity

fun registrar(c: Context, t: String) {
    val p = c.getSharedPreferences("franco", Context.MODE_PRIVATE)
    val hora = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
    p.edit().putString("stark_historial", "$hora  $t\n" + p.getString("stark_historial", "").orEmpty().take(8000)).apply()
}

/** Rejilla, anillos, barrido y onda decorativos; se detienen cuando la pantalla no está visible. */
private class Radar(c: Context, private val tono: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = tono }
    private val barrido = Paint(Paint.ANTI_ALIAS_FLAG)
    private var giro = 0f
    val animacion = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 4000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { giro = it.animatedValue as Float; postInvalidateOnAnimation() }
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        barrido.shader = SweepGradient(w / 2f, h / 2f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, (tono and 0x00FFFFFF) or 0x88000000.toInt()), floatArrayOf(0f, 0.75f, 1f))
    }
    override fun onDraw(c: Canvas) {
        val x = width / 2f; val y = height / 2f; val r = minOf(x, y) - 8
        p.strokeWidth = 1f; p.alpha = 35
        for (gx in 0..width step 60) c.drawLine(gx.toFloat(), 0f, gx.toFloat(), height.toFloat(), p)
        for (gy in 0..height step 60) c.drawLine(0f, gy.toFloat(), width.toFloat(), gy.toFloat(), p)
        c.save(); c.rotate(giro, x, y); c.drawCircle(x, y, r, barrido); c.restore()
        p.strokeWidth = 2f; p.alpha = 110
        for (k in 1..3) c.drawCircle(x, y, r * k / 3, p)
        for (k in 0 until 36) { c.save(); c.rotate(k * 10f, x, y); c.drawLine(x, y - r, x, y - r + if (k % 9 == 0) 24f else 10f, p); c.restore() }
        val onda = (giro % 180) / 180
        p.alpha = (180 * (1 - onda)).toInt(); c.drawCircle(x, y, r * onda, p)
        p.alpha = 255; p.strokeWidth = 6f
        c.drawArc(x - r * 0.83f, y - r * 0.83f, x + r * 0.83f, y + r * 0.83f, -giro, 60f, false, p)
        c.drawArc(x - r * 0.5f, y - r * 0.5f, x + r * 0.5f, y + r * 0.5f, giro * 2, 100f, false, p)
        // Núcleo tipo reactor
        val pulso = 1f + 0.08f * kotlin.math.sin(Math.toRadians(giro * 4.0)).toFloat()
        p.style = Paint.Style.FILL
        for ((escala, alfa) in listOf(0.3f to 30, 0.22f to 60, 0.14f to 120)) { p.alpha = alfa; c.drawCircle(x, y, r * escala * pulso, p) }
        p.color = Color.WHITE; c.drawCircle(x, y, r * 0.08f * pulso, p)
        p.color = tono; p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.09f
        for (k in 0 until 10) c.drawArc(x - r * 0.25f, y - r * 0.25f, x + r * 0.25f, y + r * 0.25f, k * 36f + giro / 4, 26f, false, p)
    }
}

class StarkHubActivity : ComponentActivity() {
    private lateinit var radar: Radar
    private var voz_: android.speech.tts.TextToSpeech? = null
    private lateinit var estado: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("franco", MODE_PRIVATE)
        val tono = prefs.getInt("stark_color", Tema.AZUL)
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        fun texto(t: String, s: Float) = TextView(this).apply { text = t; textSize = s; setTextColor(tono); typeface = Typeface.MONOSPACE; gravity = android.view.Gravity.CENTER; raiz.addView(this) }
        texto("S T A R K V I S I O N", 24f)
        radar = Radar(this, tono)
        raiz.addView(radar, LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.32f).toInt()))
        estado = texto("", 14f)
        fun vision(accion: Int) = Intent(this, VisionActivity::class.java).putExtra("accion", accion)
        fun abrir(c: Class<*>) = startActivity(Intent(this, c))
        val secciones = listOf<Pair<String, List<Pair<String, () -> Unit>>>>(
            "VISIÓN" to listOf("Escáner" to { startActivity(vision(-1)) }, "Análisis IA" to { abrir(AnalisisIAActivity::class.java) },
                "Visión nocturna" to { abrir(ContornosActivity::class.java) }),
            "TALLER" to listOf("Taller 3D" to { abrir(StudioActivity::class.java) }),
            "INSTRUMENTOS" to listOf("Sensores" to { abrir(SensoresActivity::class.java) }, "Analizador de sonido" to { sonido() },
                "Comando de voz" to { escuchar() }),
            "ARCHIVO" to listOf("Galería" to { startActivity(vision(11)) }, "Historial" to { historial() },
                "Exportar" to { menuExportar() }))
        acciones = secciones.flatMap { it.second }
        if (b == null && prefs.getBoolean("stark_anim", true)) {
            window.decorView.post { boot("INICIANDO STARK VISIÓN") }
            voz_ = android.speech.tts.TextToSpeech(this) {
                if (it == android.speech.tts.TextToSpeech.SUCCESS) {
                    voz_?.language = java.util.Locale("es", "ES"); voz_?.setPitch(0.9f)
                    voz_?.speak("Sistemas en línea", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "inicio")
                }
            }
        }
        for ((titulo, botones) in secciones) {
        texto("── $titulo ──", 13f)
        for (par in botones.chunked(2)) {
            val fila = LinearLayout(this)
            for ((nombre, accion) in par) fila.addView(Button(this).apply {
                text = nombre; setTextColor(tono); isAllCaps = false; typeface = Typeface.MONOSPACE; stateListAnimator = null
                background = android.graphics.drawable.GradientDrawable().apply { setColor((tono and 0x00FFFFFF) or 0x22000000); setStroke(2, tono); cornerRadius = 16f }
                setOnClickListener {
                    performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    animate().scaleX(0.93f).scaleY(0.93f).setDuration(60).withEndAction { animate().scaleX(1f).scaleY(1f).setDuration(90).start(); accion() }.start()
                }
            }, LinearLayout.LayoutParams(0, 140, 1f).apply { setMargins(8, 8, 8, 8) })
            raiz.addView(fila)
        }
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); fitsSystemWindows = true; addView(raiz) })
        if (prefs.getBoolean("stark_anim", true)) for (i in 0 until raiz.childCount) raiz.getChildAt(i).apply {
            alpha = 0f; translationY = 60f
            animate().alpha(1f).translationY(0f).setStartDelay(i * 55L).setDuration(350).start()
        }
    }

    private val exportar = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")) { destino ->
        if (destino != null) {
            val ok = runCatching {
                val p = getSharedPreferences("franco", MODE_PRIVATE)
                val lineas = ("INFORME STARKVISION\n\nREGISTROS\n" + p.getString("stark_historial", "") + "\nESCANEOS\n" + p.getString("scans", ""))
                    .lines().flatMap { if (it.isEmpty()) listOf("") else it.chunked(85) }
                val doc = android.graphics.pdf.PdfDocument()
                val pincel = Paint().apply { textSize = 11f }
                lineas.chunked(50).forEachIndexed { n, pagina ->
                    val hoja = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, n + 1).create())
                    pagina.forEachIndexed { i, t -> hoja.canvas.drawText(t, 40f, 50f + i * 15, pincel) }
                    doc.finishPage(hoja)
                }
                contentResolver.openOutputStream(destino)!!.use { doc.writeTo(it) }
                doc.close()
            }.isSuccess
            Toast.makeText(this, if (ok) "PDF guardado" else "No se pudo guardar el PDF", Toast.LENGTH_LONG).show()
        }
    }

    private var medidor: android.app.AlertDialog? = null

    fun configurar() {
        val p = getSharedPreferences("franco", MODE_PRIVATE)
        val colores = listOf(Color.CYAN, Color.GREEN, Color.rgb(255, 170, 0), Color.rgb(255, 70, 70))
        android.app.AlertDialog.Builder(this).setTitle("Pantalla principal")
            .setItems(arrayOf("Color cian", "Color verde", "Color ámbar", "Color rojo", "Activar o desactivar animaciones", "Diagnóstico y errores")) { _, i ->
                if (i == 5) { diagnose(); return@setItems }
                if (i < 4) p.edit().putInt("stark_color", colores[i]).apply()
                else p.edit().putBoolean("stark_anim", !p.getBoolean("stark_anim", true)).apply()
                recreate()
            }.show()
    }

    private fun tonos() {
        var activo = true
        var hz = 440
        val t = TextView(this).apply { text = "440 Hz"; textSize = 28f; gravity = android.view.Gravity.CENTER }
        val barra = SeekBar(this).apply {
            max = 3900; progress = 340
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) { hz = 100 + v; t.text = "$hz Hz" }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        medidor = android.app.AlertDialog.Builder(this).setTitle("Generador de tonos (volumen multimedia)")
            .setView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32); addView(t); addView(barra) })
            .setPositiveButton("Parar", null).setOnDismissListener { activo = false }.show()
        Thread {
            runCatching {
                val pista = android.media.AudioTrack(android.media.AudioManager.STREAM_MUSIC, 44100, android.media.AudioFormat.CHANNEL_OUT_MONO,
                    android.media.AudioFormat.ENCODING_PCM_16BIT, 8192, android.media.AudioTrack.MODE_STREAM)
                val bloque = ShortArray(1024)
                var fase = 0.0
                pista.play()
                while (activo) {
                    for (i in bloque.indices) { fase += 2 * Math.PI * hz / 44100; bloque[i] = (kotlin.math.sin(fase) * 9000).toInt().toShort() }
                    pista.write(bloque, 0, bloque.size)
                }
                pista.release()
            }
        }.start()
    }

    private fun menuExportar() {
        android.app.AlertDialog.Builder(this).setTitle("Exportar").setItems(arrayOf("Informe PDF", "Datos en ZIP")) { _, i ->
            if (i == 0) exportar.launch("Franco-informe.pdf") else exportarZip.launch("Franco-datos.zip")
        }.show()
    }

    private fun buscar() {
        val campo = EditText(this).apply { hint = "Palabra o fecha" }
        android.app.AlertDialog.Builder(this).setTitle("Buscar en historial").setView(campo).setNegativeButton("Cerrar", null)
            .setPositiveButton("Buscar") { _, _ ->
                val p = getSharedPreferences("franco", MODE_PRIVATE)
                val hallado = (p.getString("stark_historial", "") + "\n" + p.getString("scans", "")).lines()
                    .filter { it.isNotBlank() && it.contains(campo.text.toString(), ignoreCase = true) }
                android.app.AlertDialog.Builder(this).setTitle("${hallado.size} resultados")
                    .setMessage(hallado.joinToString("\n")).setPositiveButton("Cerrar", null).show()
            }.show()
    }

    private val exportarZip = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { destino ->
        if (destino != null) {
            val ok = runCatching {
                val p = getSharedPreferences("franco", MODE_PRIVATE)
                java.util.zip.ZipOutputStream(contentResolver.openOutputStream(destino)!!).use { zip ->
                    for ((nombre, clave) in listOf("registros.txt" to "stark_historial", "escaneos.txt" to "scans", "expedientes.txt" to "stark_expedientes")) {
                        zip.putNextEntry(java.util.zip.ZipEntry(nombre))
                        zip.write(p.getString(clave, "").orEmpty().toByteArray())
                        zip.closeEntry()
                    }
                }
            }.isSuccess
            Toast.makeText(this, if (ok) "ZIP guardado" else "No se pudo guardar el ZIP", Toast.LENGTH_LONG).show()
        }
    }

    private fun sonido() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 2); return
        }
        var activo = true
        val espectro = Espectro(this)
        val t = TextView(this).apply { textSize = 28f; gravity = android.view.Gravity.CENTER; setPadding(32, 48, 32, 48); text = "Escuchando…" }
        medidor = android.app.AlertDialog.Builder(this).setTitle("Nivel de sonido (relativo, sin calibrar)").setView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; addView(t); addView(espectro, LinearLayout.LayoutParams(-1, 600))
        })
            .setPositiveButton("Cerrar", null).setOnDismissListener { activo = false }.show()
        Thread {
            runCatching {
                val formato = android.media.AudioFormat.ENCODING_PCM_16BIT
                val canal = android.media.AudioFormat.CHANNEL_IN_MONO
                val tam = maxOf(android.media.AudioRecord.getMinBufferSize(44100, canal, formato), 8192)
                val micro = android.media.AudioRecord(android.media.MediaRecorder.AudioSource.MIC, 44100, canal, formato, tam)
                try {
                    val muestras = ShortArray(4096)
                    micro.startRecording()
                    while (activo) {
                        val n = micro.read(muestras, 0, muestras.size)
                        val hz = if (n == muestras.size) espectro.analizar(muestras) else 0
                        if (n <= 0) break
                        var suma = 0.0
                        for (i in 0 until n) suma += muestras[i].toDouble() * muestras[i]
                        val db = 20 * kotlin.math.log10(maxOf(kotlin.math.sqrt(suma / n), 1.0) / 32767)
                        runOnUiThread { t.text = "%.0f dBFS · pico %d Hz".format(db, hz) }
                    }
                } finally { micro.release() }
            }.onFailure { runOnUiThread { t.text = "Micrófono no disponible" } }
        }.start()
    }

    private var acciones: List<Pair<String, () -> Unit>> = emptyList()

    private val voz = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val dicho = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.lowercase()
        if (dicho != null) {
            val clave = listOf("rayos", "taller", "analizador", "exportar", "3d", "nocturna", "sensor", "sonido", "medi", "galería", "historial", "nivel", "linterna", "contorno", "plano", "cámara", "escáner", "configura", "expediente", "pdf", "zip", "realidad", "análisis").firstOrNull { it in dicho }
            val accion = acciones.firstOrNull { clave != null && clave in it.first.lowercase() }
            if (accion != null) accion.second() else Toast.makeText(this, "No reconozco: $dicho", Toast.LENGTH_LONG).show()
        }
    }

    private fun escuchar() {
        val i = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
        runCatching { voz.launch(i) }.onFailure { Toast.makeText(this, "Sin reconocimiento de voz", Toast.LENGTH_LONG).show() }
    }

    private fun expedientes() {
        val p = getSharedPreferences("franco", MODE_PRIVATE)
        val nombre = EditText(this).apply { hint = "Nombre y notas del nuevo expediente" }
        val previos = p.getString("stark_expedientes", "").orEmpty()
        android.app.AlertDialog.Builder(this).setTitle("Expedientes").setView(nombre)
            .setMessage(previos.ifEmpty { "Sin expedientes." }).setNegativeButton("Cerrar", null)
            .setPositiveButton("Guardar") { _, _ ->
                if (nombre.text.isNotBlank()) {
                    val ultimos = p.getString("stark_historial", "").orEmpty().lines().take(5).joinToString("\n")
                    val fecha = java.text.DateFormat.getDateTimeInstance().format(java.util.Date())
                    p.edit().putString("stark_expedientes", "── $fecha\n${nombre.text}\n$ultimos\n\n$previos").apply()
                }
            }.show()
    }

    override fun onDestroy() { voz_?.shutdown(); super.onDestroy() }

    private var luz = false
    private fun linterna() {
        val ok = runCatching {
            val m = getSystemService(android.hardware.camera2.CameraManager::class.java)
            val id = m.cameraIdList.first { m.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            m.setTorchMode(id, !luz); luz = !luz
        }.isSuccess
        if (!ok) Toast.makeText(this, "Linterna no disponible", Toast.LENGTH_SHORT).show()
    }

    private fun historial() {
        val p = getSharedPreferences("franco", MODE_PRIVATE)
        val t = "MEDICIONES\n" + p.getString("stark_historial", "").orEmpty().ifEmpty { "Vacío." } +
            "\n\nESCANEOS\n" + p.getString("scans", "").orEmpty().ifEmpty { "Vacío." }
        android.app.AlertDialog.Builder(this).setTitle("Historial").setMessage(t).setPositiveButton("Cerrar", null).setNeutralButton("Buscar") { _, _ -> buscar() }.show()
    }

    override fun onResume() {
        super.onResume()
        if (getSharedPreferences("franco", MODE_PRIVATE).getBoolean("stark_anim", true)) radar.animacion.start()
        val bateria = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val libre = filesDir.usableSpace / 1_000_000_000.0
        estado.text = "Batería $bateria %% · Espacio libre %.1f GB".format(libre)
    }

    override fun onPause() { radar.animacion.cancel(); medidor?.dismiss(); super.onPause() }
}
