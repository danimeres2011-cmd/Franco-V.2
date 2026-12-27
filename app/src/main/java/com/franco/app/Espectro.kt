package com.franco.app

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

/** Espectro real del micrófono (FFT), de 0 a 5,5 kHz. */
class Espectro(c: Context) : View(c) {
    private val p = Paint().apply { color = Tema.AZUL }
    private var barras = FloatArray(64)
    private val picos = FloatArray(64)
    private val cascada = Bitmap.createBitmap(64, 80, Bitmap.Config.ARGB_8888)
    private val marca = Paint().apply { color = Color.WHITE }

    /** Devuelve la frecuencia dominante en Hz. muestras.size debe ser potencia de 2. */
    fun analizar(muestras: ShortArray): Int {
        val n = muestras.size
        val re = DoubleArray(n) { muestras[it] / 32768.0 * (0.5 - 0.5 * cos(2 * PI * it / n)) }
        val im = DoubleArray(n)
        var j = 0
        for (i in 1 until n) {
            var bit = n / 2
            while (j and bit != 0) { j = j xor bit; bit /= 2 }
            j = j or bit
            if (i < j) re[i] = re[j].also { re[j] = re[i] }
        }
        var largo = 2
        while (largo <= n) {
            for (i in 0 until n step largo) for (k in 0 until largo / 2) {
                val a = -2 * PI * k / largo
                val u = i + k; val v = u + largo / 2
                val x = re[v] * cos(a) - im[v] * sin(a)
                val y = re[v] * sin(a) + im[v] * cos(a)
                re[v] = re[u] - x; im[v] = im[u] - y
                re[u] += x; im[u] += y
            }
            largo *= 2
        }
        val fuerza = DoubleArray(n / 8) { hypot(re[it], im[it]) }
        val nuevas = FloatArray(64) { b ->
            val m = (0 until fuerza.size / 64).maxOf { fuerza[b * fuerza.size / 64 + it] }
            ((20 * log10(m / n + 1e-9) + 90) / 80).toFloat().coerceIn(0f, 1f)
        }
        val pico = (1 until fuerza.size).maxByOrNull { fuerza[it] } ?: 0
        post {
            barras = nuevas
            // Espectrograma: desplaza una fila y pinta la más reciente arriba
            val px = IntArray(64 * 80)
            cascada.getPixels(px, 0, 64, 0, 0, 64, 80)
            cascada.setPixels(px, 0, 64, 0, 1, 64, 79)
            for (i in 0 until 64) cascada.setPixel(i, 0, Color.HSVToColor(floatArrayOf(240f * (1 - nuevas[i]), 1f, nuevas[i])))
            invalidate()
        }
        return pico * 44100 / n
    }

    override fun onDraw(c: Canvas) {
        val w = width / 64f
        val alto = height / 2f
        c.drawBitmap(cascada, null, RectF(0f, alto, width.toFloat(), height.toFloat()), null)
        if (p.shader == null) p.shader = LinearGradient(0f, alto, 0f, 0f, intArrayOf(Color.BLUE, Tema.AZUL, Color.WHITE), null, Shader.TileMode.CLAMP)
        for (k in 1..3) c.drawRect(0f, alto * k / 4f, width.toFloat(), alto * k / 4f + 1, marca)
        for (i in barras.indices) {
            picos[i] = maxOf(barras[i], picos[i] - 0.015f)
            c.drawRect(i * w, alto * (1 - barras[i]), (i + 1) * w - 3, alto, p)
            val y = alto * (1 - picos[i])
            c.drawRect(i * w, y - 5, (i + 1) * w - 3, y, marca)
        }
    }
}
