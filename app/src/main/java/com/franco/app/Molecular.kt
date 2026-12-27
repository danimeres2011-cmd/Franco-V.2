package com.franco.app

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.*
import kotlin.math.*

/** Constructor molecular con valencias comunes de átomos neutros. La geometría es esquemática. */
class MolecularActivity : Activity() {
    private class Atomo(val elemento: String, val x: Float, val y: Float, val z: Float, val padre: Atomo?, var orden: Int = 1)
    private val valencia = mapOf("C" to 4, "N" to 3, "O" to 2, "H" to 1, "F" to 1, "Cl" to 1,
        "He" to 0, "Ne" to 0, "Ar" to 0, "Na" to 1, "K" to 1, "Br" to 1, "Mg" to 2, "Ca" to 2, "B" to 3, "P" to 3, "Si" to 4, "S" to 2)
    private val colores = mapOf("C" to Color.DKGRAY, "N" to Color.rgb(60, 90, 255), "O" to Color.RED, "H" to Color.LTGRAY, "F" to Color.GREEN, "Cl" to Color.rgb(40, 170, 60))
    private val atomos = mutableListOf<Atomo>()
    private var sel: Atomo? = null
    private lateinit var vista: Vista
    private lateinit var info: TextView

    private val nombres = mapOf("H2O" to "Agua", "O2" to "Oxígeno", "H2" to "Hidrógeno", "N2" to "Nitrógeno", "He" to "Helio", "Ne" to "Neón", "Ar" to "Argón",
        "CO2" to "Dióxido de carbono", "CH4" to "Metano", "H3N" to "Amoníaco", "ClNa" to "Sal común (unidad NaCl)", "ClH" to "Cloruro de hidrógeno",
        "H2O2" to "Agua oxigenada", "C2H6O" to "Etanol o dimetil éter", "C2H4" to "Etileno", "C2H2" to "Acetileno", "C3H8" to "Propano", "O2Si" to "Sílice (unidad SiO2)", "H2S" to "Sulfuro de hidrógeno", "Cl2" to "Cloro")
    // Cada átomo: elemento, índice del átomo al que se une y orden del enlace
    private val recetas = mapOf("agua" to "O H.0.1 H.0.1", "oxigeno" to "O O.0.2", "hidrogeno" to "H H.0.1", "nitrogeno" to "N N.0.3", "helio" to "He",
        "dioxido de carbono" to "C O.0.2 O.0.2", "metano" to "C H.0.1 H.0.1 H.0.1 H.0.1", "amoniaco" to "N H.0.1 H.0.1 H.0.1", "sal" to "Na Cl.0.1",
        "etanol" to "C C.0.1 O.1.1 H.0.1 H.0.1 H.0.1 H.1.1 H.1.1 H.2.1", "agua oxigenada" to "O O.0.1 H.0.1 H.1.1")

    private fun construir(receta: String) {
        atomos.clear(); sel = null
        for (parte in receta.split(" ")) {
            val d = parte.split(".")
            if (d.size == 1) agregar(d[0], null) else { agregar(d[0], atomos[d[1].toInt()]); atomos.last().orden = d[2].toInt() }
        }
        // El CO2 es lineal: el segundo oxígeno va opuesto al primero
        if (receta.startsWith("C O.0.2 O.0.2")) atomos[2] = Atomo("O", -atomos[1].x, -atomos[1].y, -atomos[1].z, atomos[0], 2)
        sel = atomos.first()
    }

    private val conocidos = mapOf("H2O" to "O–H 96 pm, ángulo 104,5°", "CO2" to "C=O 116 pm, ángulo 180°", "CH4" to "C–H 109 pm, ángulo 109,5°",
        "H3N" to "N–H 101 pm, ángulo 107°", "O2" to "O=O 121 pm", "N2" to "N≡N 110 pm", "H2" to "H–H 74 pm")

    private fun ofrecerGuardar() {
        android.app.AlertDialog.Builder(this).setTitle("¿Guardar en la biblioteca?")
            .setPositiveButton("Guardar") { _, _ -> refrescar(guardarMolecula()) }
            .setNegativeButton("Ahora no", null).show()
    }

    private fun alTaller() {
        if (atomos.isEmpty()) { refrescar("Cree o abra antes una molécula."); return }
        moleculaAlTaller(atomos.map { it.elemento }, atomos.map { floatArrayOf(it.x, it.y, it.z) }, atomos.map { atomos.indexOf(it.padre) })
    }

    private fun alAutonomo() {
        if (atomos.isEmpty()) { refrescar("Cree o abra antes una molécula."); return }
        val lista = atomos.joinToString(", ") { it.elemento }
        startActivity(android.content.Intent(this, ConstructorActivity::class.java).putExtra("pedido", "un modelo educativo grande de una molécula con estos átomos unidos: $lista"))
    }

    private fun materiales() {
        val texto = getSharedPreferences("franco", MODE_PRIVATE).getString("materiales", "").orEmpty()
        val lista = texto.lines().filter { it.isNotBlank() }
        android.app.AlertDialog.Builder(this).setTitle(if (lista.isEmpty()) "Sin materiales guardados" else "Materiales (toca para usar en Autónomo)")
            .setItems(lista.toTypedArray()) { _, i ->
                startActivity(android.content.Intent(this, ConstructorActivity::class.java).putExtra("pedido", "un prototipo de prueba para este material: " + lista[i]))
            }.show()
    }

    private fun resultado(meta: String, linea: String, logrado: Boolean) {
        if (isFinishing) return
        val prueba = { probarHilo(logrado, linea) }
        if (!logrado) { prueba(); return }
        android.app.AlertDialog.Builder(this).setTitle("¿Guardar el material?").setMessage(linea)
            .setPositiveButton("Guardar y probar") { _, _ ->
                val prefs = getSharedPreferences("franco", MODE_PRIVATE)
                prefs.edit().putString("materiales", prefs.getString("materiales", "").orEmpty() + meta.replace('\n', ' ') + " | " + linea + "\n").apply()
                prueba()
            }
            .setNegativeButton("Solo probar") { _, _ -> prueba() }.show()
    }

    private fun pedido(texto: String) {
        val t = java.text.Normalizer.normalize(texto.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        val receta = recetas.keys.filter { Regex("\\b$it\\b").containsMatchIn(t) }.maxByOrNull { it.length }
        if (receta != null && t.split(" ").size <= receta.split(" ").size + 3) { construir(recetas.getValue(receta)); refrescar(); ofrecerGuardar() }
        else if (t.isNotBlank()) disenar(texto)
    }

    /** Propone, comprueba la carga con física básica y repite hasta cumplir o agotar 5 intentos. */
    private fun disenar(meta: String) {
        val clave = claveIA()
        if (clave.isEmpty()) { info.text = "Configure la clave de IA en ⚙."; return }
        val kg = Regex("(\\d+([.,]\\d+)?) ?kg").find(meta)?.groupValues?.get(1)?.replace(',', '.')?.toDouble()
        registro.text = "Diseñando…"
        Thread {
            var historial = ""
            var intento = 0
            var logrado = false
            var ultima = ""
            while (!logrado && intento < 5 && !isFinishing) {
                intento++
                val r = runCatching {
                    org.json.JSONObject(askAI(clave, "Diseña: $meta. Si es un mecanismo o láser, especifica componentes, fuentes de energía y modo de activación. Clasifica la dificultad del material en 'facil', 'medio' o 'dificil' según disponibilidad. Devuelve JSON: {material, resistencia_mpa, diametro_mm, complejidad, como, mecanismo: bool}. Intentos anteriores fallidos: $historial", json = true))
                }.getOrElse { e -> runOnUiThread { registro.append("\nError: ${e.message}") }; null } ?: break
                val mpa = r.optDouble("resistencia_mpa", 0.0)
                val mm = r.optDouble("diametro_mm", 0.0)
                val soporta = mpa * Math.PI * mm * mm / 4 / 9.81 // kg a rotura
                logrado = kg == null || (mpa in 0.1..3000.0 && soporta >= kg * 3)
                val linea = "Intento $intento: ${r.optString("material")}, ${mpa} MPa, ${mm} mm" +
                    (if (kg != null) " → rompe a %.1f kg".format(soporta) + if (logrado) " ✔" else " ✘ (se exige el triple)" else "")
                historial += "$linea; "
                ultima = linea
                val como = r.optString("como")
                runOnUiThread { registro.append("\n$linea" + if (logrado) "\n$como\nCálculo teórico: hay que ensayarlo antes de confiar en él." else "") }
            }
            if (kg != null && ultima.isNotEmpty()) runOnUiThread { resultado(meta, ultima, logrado) }
            if (!logrado) runOnUiThread { registro.append("\nNo se logró un diseño válido.") }
        }.start()
    }

    private lateinit var registro: TextView

    private fun usados(a: Atomo) = (if (a.padre != null) a.orden else 0) + atomos.filter { it.padre === a }.sumOf { it.orden }
    private fun libres(a: Atomo) = valencia.getValue(a.elemento) - usados(a)

    private fun agregar(e: String, base: Atomo? = sel): String? {
        if (base == null) {
            if (atomos.isNotEmpty()) return "Toque un átomo para enlazar el nuevo."
            sel = Atomo(e, 0f, 0f, 0f, null).also { atomos.add(it) }; return null
        }
        if (libres(base) < 1) return "${base.elemento} ya tiene todos sus enlaces."
        val d = listOf(-1f, 1f).flatMap { i -> listOf(-1f, 1f).flatMap { j -> listOf(-1f, 1f).map { k -> floatArrayOf(i, j, k) } } }
        val mejor = d.maxByOrNull { v -> atomos.minOf { (it.x - base.x - v[0]).pow(2) + (it.y - base.y - v[1]).pow(2) + (it.z - base.z - v[2]).pow(2) } }!!
        atomos.add(Atomo(e, base.x + mejor[0], base.y + mejor[1], base.z + mejor[2], base)); return null
    }

    private fun guardadas() = org.json.JSONObject(getSharedPreferences("franco", MODE_PRIVATE).getString("moleculas", "{}").orEmpty())

    private fun guardarMolecula(): String {
        if (atomos.isEmpty()) return "No hay átomos que guardar."
        val datos = atomos.joinToString(";") { "${it.elemento},${it.x},${it.y},${it.z},${atomos.indexOf(it.padre)},${it.orden}" }
        val formula = atomos.groupingBy { it.elemento }.eachCount().toSortedMap().entries.joinToString("") { it.key + if (it.value > 1) it.value.toString() else "" }
        val nombre = (nombres[formula] ?: formula) + " · " + formula
        val todas = guardadas().put(nombre, datos)
        getSharedPreferences("franco", MODE_PRIVATE).edit().putString("moleculas", todas.toString()).apply()
        return "Guardada: $nombre"
    }

    private fun biblioteca() {
        val todas = guardadas()
        val lista = todas.keys().asSequence().toList()
        android.app.AlertDialog.Builder(this).setTitle(if (lista.isEmpty()) "Biblioteca vacía" else "Mi biblioteca")
            .setItems(lista.toTypedArray()) { _, i ->
                atomos.clear()
                for (linea in todas.getString(lista[i]).split(";")) {
                    val d = linea.split(",")
                    atomos.add(Atomo(d[0], d[1].toFloat(), d[2].toFloat(), d[3].toFloat(), atomos.getOrNull(d[4].toInt()), d[5].toInt()))
                }
                sel = atomos.firstOrNull()
                refrescar()
            }.show()
    }

    private fun refrescar(aviso: String? = null) {
        val n = atomos.groupingBy { it.elemento }.eachCount()
        val orden = (listOf("C", "H").filter { "C" in n } + n.keys.sorted()).distinct().filter { it in n }
        val formula = orden.joinToString("") { it + if (n[it]!! > 1) n[it].toString() else "" }
        val totalFaltan = atomos.sumOf { libres(it) }
        val valida = atomos.isNotEmpty() && totalFaltan == 0
        val estado = if (valida) "valencias completas" else "incompleta: $totalFaltan enlaces libres"
        val dato = conocidos[formula]?.let { "\nDato conocido: $it. El dibujo 3D es aproximado." } ?: "\nGeometría aproximada, sin datos medidos."
        info.text = "[Modelo Educativo] ${aviso ?: if (atomos.isEmpty()) "Elija un elemento para empezar." else "${nombres[formula] ?: formula} · $formula · $estado$dato"}"
        vista.invalidate()
    }

    private inner class Vista(c: Context) : View(c) {
        private val valenciaColor = mapOf(0 to Color.RED, 1 to Color.rgb(255, 165, 0), 2 to Color.YELLOW, 3 to Color.GREEN, 4 to Color.BLUE)
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var giro = 0.5f
        private var incl = 0.3f
        private var ux = 0f
        private var uy = 0f
        private var recorrido = 0f
        private var puntos = listOf<Triple<Atomo, PointF, Float>>()

        override fun onDraw(c: Canvas) {
            val escala = minOf(width, height) / (6f + atomos.size * 0.25f)
            puntos = atomos.map { a ->
                val x = a.x * cos(giro) - a.z * sin(giro)
                val z = a.x * sin(giro) + a.z * cos(giro)
                val y = a.y * cos(incl) - z * sin(incl)
                Triple(a, PointF(width / 2 + x * escala, height / 2 + y * escala), a.y * sin(incl) + z * cos(incl))
            }.sortedByDescending { it.third }
            for ((a, q, _) in puntos) {
                val madre = puntos.firstOrNull { it.first === a.padre } ?: continue
                p.shader = null; p.color = Color.WHITE; p.strokeWidth = 7f
                for (k in 0 until a.orden) { val s = (k - (a.orden - 1) / 2f) * 18; c.drawLine(q.x + s, q.y + s, madre.second.x + s, madre.second.y + s, p) }
            }
            for ((a, q, _) in puntos) {
                val r = escala * if (a.elemento == "H") 0.3f else 0.45f
                p.shader = RadialGradient(q.x - r * 0.35f, q.y - r * 0.35f, r * 1.4f, Color.WHITE, colores[a.elemento] ?: Color.rgb(170, 90, 200), Shader.TileMode.CLAMP)
                c.drawCircle(q.x, q.y, r, p); p.shader = null
                p.color = Color.BLACK; p.textSize = r * 0.7f; p.textAlign = Paint.Align.CENTER
                c.drawText(a.elemento, q.x, q.y + r * 0.25f, p)
                p.style = Paint.Style.STROKE; p.color = valenciaColor[libres(a).coerceIn(0, 4)] ?: Color.WHITE; p.strokeWidth = 4f; c.drawCircle(q.x, q.y, r + 5, p)
                if (a === sel) { p.style = Paint.Style.STROKE; p.color = Color.CYAN; p.strokeWidth = 6f; c.drawCircle(q.x, q.y, r + 12, p); p.style = Paint.Style.FILL }
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_DOWN) recorrido = 0f
            if (e.action == MotionEvent.ACTION_MOVE) {
                giro += (e.x - ux) / 150; incl += (e.y - uy) / 150
                recorrido += abs(e.x - ux) + abs(e.y - uy); invalidate()
            }
            if (e.action == MotionEvent.ACTION_UP && recorrido < 30) {
                puntos.lastOrNull { hypot(it.second.x - e.x, it.second.y - e.y) < 80 }?.let { sel = it.first; refrescar() }
            }
            ux = e.x; uy = e.y
            return true
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        vista = Vista(this)
        info = TextView(this).apply { setTextColor(Tema.AZUL); textSize = 18f; setPadding(32, 24, 32, 24) }
        fun fila(vararg botones: Pair<String, () -> String?>) = LinearLayout(this).apply {
            for ((n, f) in botones) addView(Button(context).apply { text = n; isAllCaps = false; setOnClickListener { refrescar(f()) } }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Tema.FONDO); fitsSystemWindows = true
            addView(info); addView(vista, LinearLayout.LayoutParams(-1, 0, 1f))
            registro = TextView(context).apply { setTextColor(Color.WHITE); setPadding(32, 8, 32, 8) }
            addView(ScrollView(context).apply { addView(registro) }, LinearLayout.LayoutParams(-1, 260))
            val pedir = EditText(context).apply { hint = "crea agua · fluido de telaraña que soporte 10 kg"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); isSingleLine = true }
            addView(pedir)
            addView(Button(context).apply { text = "Crear"; setOnClickListener { pedido(pedir.text.toString()) } })
            addView(fila("C" to { agregar("C") }, "H" to { agregar("H") }, "O" to { agregar("O") }, "N" to { agregar("N") }, "F" to { agregar("F") }, "Cl" to { agregar("Cl") }))
            addView(fila("He" to { agregar("He") }, "Na" to { agregar("Na") }, "S" to { agregar("S") }, "P" to { agregar("P") }, "Si" to { agregar("Si") }, "Ca" to { agregar("Ca") }))
            addView(fila("Enlace ×1/2/3" to {
                val a = sel; val m = a?.padre
                if (a == null || m == null) "Seleccione un átomo enlazado." else {
                    val maximo = minOf(3, a.orden + libres(a), a.orden + libres(m))
                    a.orden = if (a.orden >= maximo) 1 else a.orden + 1; null
                }
            }, "Completar H" to { atomos.toList().forEach { a -> repeat(libres(a)) { agregar("H", a) } }; null },
                "Borrar todo" to { atomos.clear(); sel = null; null }))
            addView(fila("Guardar molécula" to { guardarMolecula() }, "Mi biblioteca" to { biblioteca(); null }, "Tabla periódica" to { tablaPeriodica { s -> refrescar(if (s in valencia) agregar(s) else "El constructor aún no admite $s.") }; null }))
            addView(fila("Usar en 3D" to { alTaller(); null }, "Usar en Autónomo" to { alAutonomo(); null }, "Materiales" to { materiales(); null }))
        })
        refrescar()
    }
}
