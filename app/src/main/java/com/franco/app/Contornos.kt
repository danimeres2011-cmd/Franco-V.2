package com.franco.app

import android.Manifest.permission.CAMERA
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.*
import android.os.Bundle
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.min

/** Visión nocturna digital: promedia fotogramas y amplifica la luz disponible. */
class ContornosActivity : ComponentActivity() {
    private val hilo = Executors.newSingleThreadExecutor()
    private lateinit var vista: PreviewView
    private lateinit var salida: ImageView
    private lateinit var aviso: TextView
    private var anterior: IntArray? = null
    private var suave: FloatArray? = null
    private var nocturna = false
    private var ultimo = 0L
    @Volatile private var color = Tema.AZUL
    @Volatile private var refuerzo = 1f
    private val umbral = 12

    private val permiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) camara() else aviso.text = "Sin permiso de cámara."
    }

    private fun camara() {
        val c = LifecycleCameraController(this)
        c.setImageAnalysisAnalyzer(hilo) { procesar(it) }
        c.bindToLifecycle(this); vista.controller = c
        if (nocturna) c.initializationFuture.addListener({
            c.cameraInfo?.exposureState?.let { e -> if (e.isExposureCompensationSupported) c.cameraControl?.setExposureCompensationIndex(e.exposureCompensationRange.upper) }
        }, mainExecutor)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        nocturna = true
        if (nocturna) color = Color.GREEN
        vista = PreviewView(this)
        salida = ImageView(this).apply { setBackgroundColor(Color.BLACK); scaleType = ImageView.ScaleType.FIT_CENTER }
        aviso = TextView(this).apply { setTextColor(Tema.AZUL); setPadding(24, 16, 24, 16); text = if (nocturna) "NOCTURNA AMPLIFICADA · necesita algo de luz" else "SIMULACIÓN DE CONTORNOS · no atraviesa objetos" }
        val barra = SeekBar(this).apply {
            max = 40; progress = 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, u: Boolean) { refuerzo = 0.5f + v / 20f }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        val boton = Button(this).apply {
            text = "Fósforo: verde / blanco / ámbar"
            setOnClickListener { color = when (color) { Color.GREEN -> Color.WHITE; Color.WHITE -> Color.rgb(255, 180, 40); else -> Color.GREEN } }
        }
        val marco = FrameLayout(this).apply { addView(vista); addView(salida) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); fitsSystemWindows = true
            addView(aviso); addView(marco, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(TextView(context).apply { text = "Ganancia"; setTextColor(Tema.AZUL) })
            addView(barra); addView(boton)
        })
        if (checkSelfPermission(CAMERA) == PERMISSION_GRANTED) camara() else permiso.launch(CAMERA)
    }

    private fun procesar(imagen: ImageProxy) {
        imagen.use {
            val plano = it.planes[0]
            val paso = (it.width / 240).coerceAtLeast(1)
            val w = it.width / paso
            val h = it.height / paso
            val gris = IntArray(w * h) { i ->
                plano.buffer.get((i / w) * paso * plano.rowStride + (i % w) * paso * plano.pixelStride).toInt() and 255
            }
            val puntos = IntArray(w * h) { Color.BLACK }
            if (nocturna) {
                // Promedia fotogramas (menos ruido) y amplifica según la luz disponible
                val m = suave?.takeIf { s -> s.size == gris.size } ?: FloatArray(gris.size) { i -> gris[i].toFloat() }
                for (i in gris.indices) m[i] = m[i] * 0.7f + gris[i] * 0.3f
                suave = m
                val ganancia = (110f / m.average().toFloat().coerceAtLeast(1f)).coerceIn(1f, 8f) * refuerzo
                for (i in puntos.indices) {
                    // Viñeta de visor y líneas de barrido
                    val dx = (i % w - w / 2f) / w; val dy = (i / w - h / 2f) / h
                    val visor = (1.4f - 3.2f * (dx * dx + dy * dy)).coerceIn(0f, 1f) * if (i / w % 3 == 0) 0.8f else 1f
                    val v = (min(255f, m[i] * ganancia) * visor).toInt()
                    puntos[i] = Color.rgb(Color.red(color) * v / 255, Color.green(color) * v / 255, Color.blue(color) * v / 255)
                }
            }
            val previo = anterior
            var cambio = 0L
            if (previo != null && previo.size == gris.size) for (i in gris.indices) cambio += abs(gris[i] - previo[i])
            anterior = gris
            val movimiento = cambio / gris.size > umbral
            val base = Bitmap.createBitmap(puntos, w, h, Bitmap.Config.ARGB_8888)
            val giro = Matrix().apply { postRotate(it.imageInfo.rotationDegrees.toFloat()) }
            val dibujo = Bitmap.createBitmap(base, 0, 0, w, h, giro, true)
            runOnUiThread {
                salida.setImageBitmap(dibujo)
                aviso.text = (if (nocturna) "NOCTURNA AMPLIFICADA · " else "SIMULACIÓN DE CONTORNOS · ") + if (movimiento) "MOVIMIENTO (imagen o cámara)" else "sin movimiento"
                val ahora = System.currentTimeMillis()
                if (movimiento && ahora - ultimo > 10_000) { ultimo = ahora; registrar(this, "Movimiento detectado") }
            }
        }
    }

    override fun onDestroy() { hilo.shutdown(); super.onDestroy() }
}
