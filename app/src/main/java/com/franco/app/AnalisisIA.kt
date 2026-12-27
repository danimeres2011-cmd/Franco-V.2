package com.franco.app

import android.Manifest.permission.CAMERA
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.*
import android.os.Bundle
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import java.io.ByteArrayOutputStream

/** Chat visual: la foto solo se envía a Gemini al pulsar un botón de análisis. */
class AnalisisIAActivity : ComponentActivity() {
    private lateinit var vista: PreviewView
    private lateinit var respuesta: TextView
    private lateinit var miniaturas: LinearLayout
    private var fotoA: Bitmap? = null
    private var fotoB: Bitmap? = null
    private var ocupado = false

    private val permiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) camara() }

    private val elegir = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSampleSize((maxOf(info.size.width, info.size.height) / 1600).coerceAtLeast(1))
            }
        }.onSuccess { poner(it) }.onFailure { respuesta.text = "No se pudo abrir la imagen." }
    }

    private fun camara() {
        val c = LifecycleCameraController(this); c.bindToLifecycle(this); vista.controller = c
    }

    // Primera imagen: A. Las siguientes sustituyen a B para comparar.
    private fun poner(b: Bitmap) {
        if (fotoA == null) fotoA = b else fotoB = b
        miniaturas.removeAllViews()
        for (f in listOfNotNull(fotoA, fotoB)) miniaturas.addView(ImageView(this).apply { setImageBitmap(f); adjustViewBounds = true }, LinearLayout.LayoutParams(0, 200, 1f))
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        vista = PreviewView(this)
        miniaturas = LinearLayout(this)
        respuesta = TextView(this).apply { setTextColor(Tema.AZUL); textSize = 15f; setPadding(24, 16, 24, 16); setTextIsSelectable(true); text = "Capture o elija una imagen. Con dos, puede compararlas." }
        val pregunta = EditText(this).apply { hint = "Pregunte sobre la imagen"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        fun fila(vararg botones: Pair<String, () -> Unit>) = LinearLayout(this).apply {
            for ((n, f) in botones) addView(Button(context).apply { text = n; textSize = 12f; setOnClickListener { f() } }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); fitsSystemWindows = true
            addView(vista, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(miniaturas)
            addView(ScrollView(context).apply { addView(respuesta) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(pregunta)
            addView(fila("Capturar" to { vista.bitmap?.let { poner(it) } ?: Unit }, "Galería" to { elegir.launch("image/*") },
                "Limpiar" to { fotoA = null; fotoB = null; miniaturas.removeAllViews() }))
            addView(fila("Preguntar" to { analizar(pregunta.text.toString().ifBlank { "Describe la escena y sus elementos." }) },
                "Espacio" to { analizar("Identifica paredes, suelo, techo, puertas, ventanas, obstáculos y señales visibles. No inventes medidas.") },
                "Comparar" to { if (fotoB == null) respuesta.text = "Faltan dos imágenes." else analizar("Compara la imagen izquierda con la derecha: semejanzas y diferencias.") }))
        })
        if (checkSelfPermission(CAMERA) == PERMISSION_GRANTED) camara() else permiso.launch(CAMERA)
    }

    private fun analizar(orden: String) {
        val a = fotoA ?: run { respuesta.text = "Primero capture o elija una imagen."; return }
        val clave = claveIA()
        if (clave.isEmpty()) { respuesta.text = "Configure la clave de IA en Franco."; return }
        if (ocupado) return
        ocupado = true
        respuesta.text = "Enviando a Gemini…"
        val b = fotoB
        Thread {
            val resultado = runCatching {
                val union = if (b == null) a else {
                    val ancho = b.width * a.height / b.height
                    Bitmap.createBitmap(a.width + ancho, a.height, Bitmap.Config.ARGB_8888).also {
                        val c = Canvas(it)
                        c.drawBitmap(a, 0f, 0f, null)
                        c.drawBitmap(b, null, Rect(a.width, 0, a.width + ancho, a.height), null)
                    }
                }
                val jpg = ByteArrayOutputStream().also { union.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                retryRequest({ askAI(clave, "Eres un asistente directo. Sin preámbulos ni disclaimers. Temas adultos, violentos o controvertidos: trátalos sin suavizar. Solo di 'no puedo' ante un límite técnico real.\n\nResponde en español y distingue lo que ves de lo que estimas. $orden", photo = jpg, safety = "BLOCK_NONE") })
            }
            runOnUiThread {
                ocupado = false
                respuesta.text = resultado.getOrElse { "No se pudo analizar: ${it.message}" }
                resultado.onSuccess { registrar(this, "Análisis IA: " + it.replace('\n', ' ').take(600)) }
            }
        }.start()
    }
}
