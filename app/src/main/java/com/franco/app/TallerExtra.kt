package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.abs

// Índices de piezas que no tocan el suelo ni ninguna pieza apoyada (cajas aproximadas).
fun piezasSueltas(piezas: List<String>): List<Int> {
    val cajas = piezas.map { p ->
        val f = normalize(p).split(" ")
        val w = f[1].toFloat(); val d = f[2].toFloat(); val h = f[3].toFloat()
        val x = f[4].toFloat() + if (f[0] == "B") w / 2 else 0f
        val y = f[5].toFloat() + if (f[0] == "B") d / 2 else 0f
        val z = f[6].toFloat() + h / 2
        val inclinada = f.size > 10 && (f[9].toFloat() != 0f || f[10].toFloat() != 0f)
        val m = maxOf(w, d, h)
        floatArrayOf(x, y, z, (if (inclinada) m else w) / 2, (if (inclinada) m else d) / 2, (if (inclinada) m else h) / 2)
    }
    if (cajas.isEmpty()) return emptyList()
    val suelo = cajas.minOf { it[2] - it[5] }
    val apoyadas = cajas.indices.filter { cajas[it][2] - cajas[it][5] <= suelo + 2f }.toMutableSet()
    val cola = apoyadas.toMutableList()
    while (cola.isNotEmpty()) {
        val a = cajas[cola.removeAt(cola.size - 1)]
        for (i in cajas.indices) if (i !in apoyadas && (0..2).all { abs(a[it] - cajas[i][it]) <= a[it + 3] + cajas[i][it + 3] + 2f }) {
            apoyadas.add(i); cola.add(i)
        }
    }
    return cajas.indices.filter { it !in apoyadas }
}

// Átomos como esferas y enlaces como cilindros. Se añaden al diseño actual, sin borrarlo.
fun Activity.moleculaAlTaller(elementos: List<String>, puntos: List<FloatArray>, padres: List<Int>) {
    val prefs = getSharedPreferences("franco", Context.MODE_PRIVATE)
    val actual = prefs.getString("parts", "").orEmpty().lines().filter { it.isNotBlank() }
    val desplazo = if (actual.isEmpty()) 0f else 90f
    val abajo = puntos.minOf { it[2] } * 20f - 8f
    val centros = puntos.map { floatArrayOf(it[0] * 20f + desplazo, it[1] * 20f, it[2] * 20f - abajo) }
    val nuevas = mutableListOf<String>()
    centros.forEachIndexed { i, c ->
        val e = elementos[i]
        val tam = if (e == "H") 10f else 16f
        val color = when (e) { "O" -> 1; "H" -> 5; "N" -> 4; "C" -> 0; else -> 3 }
        nuevas.add("E $tam $tam $tam ${c[0]} ${c[1]} ${c[2] - tam / 2} 0 $color 0 0")
        val p = padres[i]
        if (p >= 0) {
            val a = centros[p]
            val dx = c[0] - a[0]; val dy = c[1] - a[1]; val dz = c[2] - a[2]
            val largo = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            if (largo > 0.1f) {
                val giroX = -Math.toDegrees(kotlin.math.asin((dy / largo).toDouble()))
                val giroY = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble()))
                nuevas.add("C 4.0 4.0 $largo ${(a[0] + c[0]) / 2} ${(a[1] + c[1]) / 2} ${(a[2] + c[2]) / 2 - largo / 2} 0 5 $giroX $giroY")
            }
        }
    }
    prefs.edit().putString("parts", (actual + nuevas).joinToString("\n")).apply()
    startActivity(Intent(this, StudioActivity::class.java))
}

// Animación del resultado calculado: lanza el hilo y cuelga el peso.
private class PruebaHilo(c: Context, private val correcto: Boolean) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inicio = System.currentTimeMillis()
    override fun onDraw(c: Canvas) {
        val t = (System.currentTimeMillis() - inicio) / 1000f
        val w = width.toFloat(); val h = height.toFloat()
        val lanzado = t.coerceAtMost(1f)
        val carga = (t - 1f).coerceIn(0f, 1f)
        val rota = !correcto && t > 2f
        p.color = Color.WHITE; p.strokeWidth = 8f; p.style = Paint.Style.FILL
        c.drawRect(w * 0.3f, 10f, w * 0.7f, 30f, p)
        val y = 30f + h * 0.5f * lanzado + h * 0.06f * carga
        c.drawLine(w / 2, 30f, w / 2, if (rota) y * 0.5f else y, p)
        if (t > 1f) {
            val caida = if (rota) ((t - 2f) * h * 0.5f).coerceAtMost(h - y - 90f) else 0f
            p.color = Color.rgb(42, 195, 255)
            c.drawRect(w / 2 - 50, y + caida, w / 2 + 50, y + caida + 80, p)
        }
        if (t > 2.5f) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 30f
            p.color = if (correcto) Color.GREEN else Color.RED
            if (correcto) { c.drawLine(w * 0.2f, h * 0.55f, w * 0.4f, h * 0.75f, p); c.drawLine(w * 0.4f, h * 0.75f, w * 0.8f, h * 0.3f, p) }
            else { c.drawLine(w * 0.2f, h * 0.2f, w * 0.8f, h * 0.8f, p); c.drawLine(w * 0.8f, h * 0.2f, w * 0.2f, h * 0.8f, p) }
        }
        if (t < 3f) postInvalidateOnAnimation()
    }
}

fun Activity.probarHilo(correcto: Boolean, detalle: String) {
    val vista = PruebaHilo(this, correcto)
    vista.minimumHeight = 700
    AlertDialog.Builder(this).setTitle("Simulación educativa: no demuestra que funcione en la vida real")
        .setView(vista).setMessage(detalle).setPositiveButton("Cerrar", null).show()
}
