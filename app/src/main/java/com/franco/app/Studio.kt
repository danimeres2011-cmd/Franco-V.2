package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.provider.MediaStore
import android.view.MotionEvent
import android.view.View
import android.widget.*
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import android.view.ScaleGestureDetector
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin

// Pieza: "tipo ancho fondo alto x y z giro color" (mm)
val COLORS = intArrayOf(0xFF00E5FF.toInt(), 0xFFFF3B30.toInt(), 0xFFFFC400.toInt(), 0xFF69F0AE.toInt(), 0xFFB388FF.toInt(), 0xFFECEFF1.toInt())

fun normalize(part: String): String {
    val f = part.split(" ")
    if (f[0] == "B" && f.size == 7) return "B ${f[1]} ${f[3]} ${f[2]} ${f[4]} ${f[5]} ${f[6]} 0 0"
    if (f[0] == "C" && f.size == 6) return "C ${f[1]} ${f[1]} ${f[2]} ${f[3]} ${f[4]} ${f[5]} 0 0"
    return part
}

fun triangles(part: String): List<FloatArray> {
    val f = normalize(part).split(" ")
    val n = f.drop(1).map { it.toFloat() }
    val type = f[0]
    val sides = when (type) { "B", "P" -> 4; "H" -> 6; "G" -> 48; else -> 32 }
    val arc = (0..12).map { -Math.PI / 2 + it * Math.PI / 12 }
    val profile: List<Pair<Double, Double>> = when (type) {
        "N", "P" -> listOf(0.0 to 0.0, 1.0 to 0.0, 0.0 to 1.0)
        "E" -> arc.map { cos(it) to (sin(it) + 1) / 2 }
        "U" -> listOf(0.0 to 0.0) + (0..9).map { cos(it * Math.PI / 18) to sin(it * Math.PI / 18) }
        "D" -> (0..12).map { 0.75 + 0.25 * cos(it * Math.PI / 6) to 0.5 + 0.5 * sin(it * Math.PI / 6) }
        "T" -> listOf(0.7 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.7 to 1.0, 0.7 to 0.0)
        else -> listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0)
    }
    val turn = n[6] * Math.PI / 180
    fun ring(i: Int, p: Pair<Double, Double>): FloatArray {
        val r = p.first
        var dx: Double
        var dy: Double
        if (type == "B") {
            val c = i % 4
            dx = if (c == 1 || c == 2) n[0] / 2.0 else -n[0] / 2.0
            dy = if (c >= 2) n[1] / 2.0 else -n[1] / 2.0
            dx *= r
            dy *= r
        } else {
            val a = i % sides * 2 * Math.PI / sides
            val tooth = if (type == "G" && i % 4 >= 2) 0.8 else 1.0
            dx = n[0] / 2.0 * r * tooth * cos(a)
            dy = n[1] / 2.0 * r * tooth * sin(a)
        }
        val cx = n[3] + if (type == "B") n[0] / 2 else 0f
        val cy = n[4] + if (type == "B") n[1] / 2 else 0f
        // Inclinación opcional (campos 10 y 11) alrededor del centro de la pieza
        val ax = n.getOrElse(8) { 0f } * Math.PI / 180
        val ay = n.getOrElse(9) { 0f } * Math.PI / 180
        val lx = dx * cos(turn) - dy * sin(turn)
        val ly = dx * sin(turn) + dy * cos(turn)
        val lz = n[2] * (p.second - 0.5)
        val y1 = ly * cos(ax) - lz * sin(ax)
        val z1 = ly * sin(ax) + lz * cos(ax)
        val x2 = lx * cos(ay) + z1 * sin(ay)
        val z2 = z1 * cos(ay) - lx * sin(ay)
        return floatArrayOf((cx + x2).toFloat(), (cy + y1).toFloat(), (n[5] + n[2] / 2 + z2).toFloat())
    }
    val out = mutableListOf<FloatArray>()
    fun face(a: FloatArray, b: FloatArray, c: FloatArray) {
        if (!a.contentEquals(b) && !b.contentEquals(c) && !a.contentEquals(c)) out.add(a + b + c)
    }
    for (i in 0 until sides) for (j in 0 until profile.size - 1) {
        face(ring(i, profile[j]), ring(i + 1, profile[j]), ring(i + 1, profile[j + 1]))
        face(ring(i, profile[j]), ring(i + 1, profile[j + 1]), ring(i, profile[j + 1]))
    }
    return out
}

class Model(c: Context) : View(c) {
    var mesh: List<Pair<FloatArray, Int>> = emptyList()
    var spin = false
    var grid = true
    var holograma = false
    var onDrag: ((Float, Float) -> Unit)? = null
    private var scalePx = 1f
    private var startX = 0f
    private var startY = 0f
    private var pinched = false
    private var yaw = 0.6f
    private var pitch = 0.5f
    private var zoom = 1f
    private var lastX = 0f
    private var lastY = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean { zoom = (zoom * d.scaleFactor).coerceIn(0.3f, 4f); invalidate(); return true }
    })

    fun top() { yaw = 0f; pitch = 1.5708f; invalidate() }
    fun front() { yaw = 0f; pitch = 0f; invalidate() }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        pinch.onTouchEvent(e)
        val drag = onDrag
        if (drag != null) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { startX = e.x; startY = e.y; pinched = false }
            if (e.pointerCount > 1) pinched = true
            if (e.actionMasked == MotionEvent.ACTION_UP && !pinched && kotlin.math.hypot(e.x - startX, e.y - startY) > 12f)
                drag((e.x - startX) / scalePx, (startY - e.y) / scalePx)
            return true
        }
        if (e.action == MotionEvent.ACTION_MOVE && e.pointerCount == 1 && !pinch.isInProgress) { yaw += (e.x - lastX) / 200; pitch += (e.y - lastY) / 200; invalidate() }
        lastX = e.x
        lastY = e.y
        return true
    }

    private var normales: List<FloatArray> = emptyList()
    private var normalesDe: List<Pair<FloatArray, Int>>? = null

    private fun unitario(v: FloatArray, i: Int = 0) {
        val l = maxOf(0.00001f, sqrt(v[i] * v[i] + v[i + 1] * v[i + 1] + v[i + 2] * v[i + 2]))
        v[i] /= l; v[i + 1] /= l; v[i + 2] /= l
    }

    /** Promedia normales de caras vecinas; respeta las aristas vivas (más de unos 40 grados). */
    private fun suavizar(): List<FloatArray> {
        val caras = mesh.map { (t, _) ->
            val ux = t[3] - t[0]; val uy = t[4] - t[1]; val uz = t[5] - t[2]
            val vx = t[6] - t[0]; val vy = t[7] - t[1]; val vz = t[8] - t[2]
            floatArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx).also { unitario(it) }
        }
        fun clave(t: FloatArray, v: Int) = Triple((t[v * 3] * 100).toInt(), (t[v * 3 + 1] * 100).toInt(), (t[v * 3 + 2] * 100).toInt())
        val vecinas = HashMap<Triple<Int, Int, Int>, MutableList<FloatArray>>()
        mesh.forEachIndexed { i, m -> for (v in 0..2) vecinas.getOrPut(clave(m.first, v)) { mutableListOf() }.add(caras[i]) }
        return mesh.indices.map { i ->
            val propia = caras[i]
            val r = FloatArray(9)
            for (v in 0..2) {
                for (n in vecinas.getValue(clave(mesh[i].first, v))) {
                    val d = n[0] * propia[0] + n[1] * propia[1] + n[2] * propia[2]
                    if (abs(d) > 0.76f) for (e in 0..2) r[v * 3 + e] += if (d < 0) -n[e] else n[e]
                }
                unitario(r, v * 3)
            }
            r
        }
    }

    override fun onDraw(c: Canvas) {
        val lo = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        val hi = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (m in mesh) for (i in m.first.indices) { lo[i % 3] = minOf(lo[i % 3], m.first[i]); hi[i % 3] = maxOf(hi[i % 3], m.first[i]) }
        if (mesh.isEmpty()) { lo.fill(-50f); hi.fill(50f) }
        val mid = FloatArray(3) { (lo[it] + hi[it]) / 2 }
        val max = maxOf(1f, hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2]) / 2
        val k = minOf(width, height) * 0.36f * zoom / max
        scalePx = k
        fun project(x: Float, y: Float, z: Float): FloatArray {
            val px = x - mid[0]; val py = y - mid[1]; val pz = z - mid[2]
            val rx = px * cos(yaw) - py * sin(yaw)
            val ry = px * sin(yaw) + py * cos(yaw)
            return floatArrayOf(width / 2f + rx * k, height / 2f - (pz * cos(pitch) + ry * sin(pitch)) * k, ry * cos(pitch) - pz * sin(pitch))
        }
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(width / 2f, height * 0.4f, maxOf(width, height) * 0.8f + 1, Color.rgb(45, 58, 74), Color.rgb(5, 8, 14), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE; paint.color = 0x3300E5FF; paint.strokeWidth = 1f
        if (grid) for (i in -5..5) {
            val g = i * max / 4
            val e = max * 1.25f
            for ((a, b) in listOf(project(mid[0] + g, mid[1] - e, lo[2]) to project(mid[0] + g, mid[1] + e, lo[2]), project(mid[0] - e, mid[1] + g, lo[2]) to project(mid[0] + e, mid[1] + g, lo[2]))) c.drawLine(a[0], a[1], b[0], b[1], paint)
        }
        // Sombra proyectada en el suelo
        paint.style = Paint.Style.FILL; paint.color = 0x22000000
        for (m in mesh) {
            val sombra = Path()
            for (n in 0..2) {
                val h = m.first[n * 3 + 2] - lo[2]
                val q = project(m.first[n * 3] - h * 0.35f, m.first[n * 3 + 1] + h * 0.45f, lo[2])
                if (n == 0) sombra.moveTo(q[0], q[1]) else sombra.lineTo(q[0], q[1])
            }
            sombra.close(); c.drawPath(sombra, paint)
        }
        // Sombreado suave por vértice (Gouraud) con brillo especular
        if (normalesDe !== mesh) { normales = suavizar(); normalesDe = mesh }
        val o = project(0f, 0f, 0f)[2]
        val vista = floatArrayOf(o - project(1f, 0f, 0f)[2], o - project(0f, 1f, 0f)[2], o - project(0f, 0f, 1f)[2]).also { unitario(it) }
        val luz = floatArrayOf(0.6f, -0.3f, 0.8f).also { unitario(it) }
        val medio = floatArrayOf(luz[0] + vista[0], luz[1] + vista[1], luz[2] + vista[2]).also { unitario(it) }
        fun punto(n: FloatArray, i: Int, v: FloatArray) = n[i] * v[0] + n[i + 1] * v[1] + n[i + 2] * v[2]
        val caras = mesh.indices.map { i -> val m = mesh[i].first; i to (0..2).map { project(m[it * 3], m[it * 3 + 1], m[it * 3 + 2]) } }
            .sortedByDescending { f -> f.second[0][2] + f.second[1][2] + f.second[2][2] }
        val xy = FloatArray(caras.size * 6)
        val tonos = IntArray(caras.size * 6)
        var pos = 0
        for ((i, p) in caras) {
            val base = mesh[i].second
            val n = normales[i]
            for (v in 0..2) {
                val signo = if (punto(n, v * 3, vista) < 0) -1f else 1f
                val difusa = maxOf(0f, signo * punto(n, v * 3, luz))
                val cielo = 0.5f + 0.5f * signo * n[v * 3 + 2]
                val canto = 1f - minOf(1f, abs(punto(n, v * 3, vista)))
                val brillo = maxOf(0f, signo * punto(n, v * 3, medio)).pow(64) * 220f
                val l = 0.25f + 0.65f * difusa + 0.15f * cielo
                fun c8(x: Int, reflejo: Float) = (x * l + brillo + canto * canto * canto * reflejo).toInt().coerceIn(0, 255)
                xy[pos] = p[v][0]; xy[pos + 1] = p[v][1]
                tonos[pos / 2] = Color.rgb(c8(Color.red(base), 90f), c8(Color.green(base), 120f), c8(Color.blue(base), 160f))
                pos += 2
            }
        }
        paint.style = Paint.Style.FILL; paint.color = Color.WHITE
        if (holograma) for (n in 0 until pos / 2) {
            val luzN = (Color.red(tonos[n]) + Color.green(tonos[n]) + Color.blue(tonos[n])) / 3
            tonos[n] = Color.argb(150, luzN / 6, minOf(255, luzN + 60), 255)
        }
        if (pos > 0) c.drawVertices(Canvas.VertexMode.TRIANGLES, pos, xy, 0, null, 0, tonos, 0, null, 0, 0, paint)
        if (holograma) {
            // Aristas luminosas y línea de barrido
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f; paint.color = 0x8066F0FF.toInt()
            for (q in 0 until pos step 6) {
                c.drawLine(xy[q], xy[q + 1], xy[q + 2], xy[q + 3], paint); c.drawLine(xy[q + 2], xy[q + 3], xy[q + 4], xy[q + 5], paint)
            }
            val barrido = (android.os.SystemClock.uptimeMillis() % 2500) / 2500f * height
            paint.strokeWidth = 4f; c.drawLine(0f, barrido, width.toFloat(), barrido, paint)
            paint.style = Paint.Style.FILL; postInvalidateDelayed(32)
        }
        if (spin) { yaw += 0.012f; postInvalidateOnAnimation() }
    }
}

class StudioActivity : Activity() {
    private lateinit var model: Model
    private val prefs by lazy { getSharedPreferences("franco", MODE_PRIVATE) }
    private fun parts() = prefs.getString("parts", "").orEmpty().lines().filter { it.isNotBlank() }
    private var selected = 0
    private val undo = mutableListOf<List<String>>()
    private lateinit var info: TextView
    private fun store(list: List<String>, remember: Boolean = true) {
        if (remember) undo.add(parts())
        prefs.edit().putString("parts", list.joinToString("\n") { normalize(it) }).apply()
        selected = selected.coerceIn(0, maxOf(0, list.size - 1))
        refresh()
    }
    private fun refresh() {
        val list = parts()
        model.mesh = list.flatMapIndexed { i, p ->
            val color = if (i == selected) Color.YELLOW else COLORS[normalize(p).split(" ")[8].toInt() % COLORS.size]
            triangles(p).map { it to color }
        }
        info.text = if (list.isEmpty()) "TALLER STARK · añada una pieza" else {
            val f = normalize(list[selected]).split(" ")
            "Pieza ${selected + 1}/${list.size} · ${f[1].toFloat().toInt()} × ${f[2].toFloat().toInt()} × ${f[3].toFloat().toInt()} mm"
        }
        model.invalidate()
    }

    private fun change(edit: (MutableList<String>) -> Unit) {
        val list = parts().map { normalize(it) }
        if (list.isEmpty()) return
        val f = list[selected].split(" ").toMutableList()
        edit(f)
        store(list.mapIndexed { i, p -> if (i == selected) f.joinToString(" ") else p })
    }

    private fun move(axis: Int, d: Float) = change { it[axis] = (it[axis].toFloat() + d).toString() }
    private fun size(axis: List<Int>, k: Float) = change { f -> axis.forEach { f[it] = (f[it].toFloat() * k).toString() } }

    private fun save() {
        val field = EditText(this)
        AlertDialog.Builder(this).setTitle("Nombre del diseño").setView(field).setPositiveButton("Guardar") { _, _ ->
            val all = JSONObject(prefs.getString("designs", "{}").orEmpty())
            all.put(field.text.toString().ifBlank { "Diseño" }, parts().joinToString("\n"))
            prefs.edit().putString("designs", all.toString()).apply()
        }.show()
    }

    private fun load() {
        val all = JSONObject(prefs.getString("designs", "{}").orEmpty())
        val names = all.keys().asSequence().toList()
        AlertDialog.Builder(this).setTitle("Mis diseños").setItems(names.toTypedArray()) { _, i -> store(all.getString(names[i]).lines().filter { it.isNotBlank() }) }.show()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        model = Model(this)
        info = TextView(this); info.setTextColor(Color.CYAN); info.textSize = 16f; info.setPadding(24, 12, 24, 12)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL; root.fitsSystemWindows = true; root.background = Fondo()
        root.addView(info); root.addView(model, LinearLayout.LayoutParams(-1, 0, 1f))
        fun row(vararg items: Pair<String, () -> Unit>) {
            val line = LinearLayout(this)
            for ((name, action) in items) {
                val v = Button(this); v.text = name; v.textSize = 12f; v.setOnClickListener { action() }
                line.addView(v)
            }
            val scroller = HorizontalScrollView(this); scroller.addView(line); root.addView(scroller)
        }
        fun add(type: String) { selected = parts().size; store(parts() + "$type 30 30 30 0 0 0 0 0") }
        row("Cubo" to { add("B") }, "Cilindro" to { add("C") }, "Esfera" to { add("E") }, "Cono" to { add("N") }, "Pirámide" to { add("P") },
            "Toro" to { add("D") }, "Tubo" to { add("T") }, "Hexágono" to { add("H") }, "Cúpula" to { add("U") }, "Engranaje" to { add("G") })
        row("Siguiente" to { if (parts().isNotEmpty()) { selected = (selected + 1) % parts().size; refresh() } },
            "← X" to { move(4, -5f) }, "X →" to { move(4, 5f) }, "Y −" to { move(5, -5f) }, "Y +" to { move(5, 5f) }, "Bajar" to { move(6, -5f) }, "Subir" to { move(6, 5f) })
        row("Grande" to { size(listOf(1, 2, 3), 1.2f) }, "Pequeño" to { size(listOf(1, 2, 3), 0.8f) }, "Más alto" to { size(listOf(3), 1.2f) },
            "Más ancho" to { size(listOf(1), 1.2f) }, "Más fondo" to { size(listOf(2), 1.2f) }, "Girar" to { change { it[7] = (it[7].toFloat() + 15f).toString() } },
            "Color" to { change { it[8] = ((it[8].toInt() + 1) % COLORS.size).toString() } },
            "Duplicar" to { val list = parts(); if (list.isNotEmpty()) { val copy = list[selected]; selected = list.size; store(list + copy); move(4, 10f) } },
            "Borrar" to { store(parts().filterIndexed { i, _ -> i != selected }) })
        row("Modelos" to { presets() }, "Deshacer" to { if (undo.isNotEmpty()) store(undo.removeAt(undo.size - 1), false) },
            "Visor GLB" to { startActivity(android.content.Intent(this, GlbActivity::class.java)) }, "Holograma" to { model.holograma = !model.holograma; model.invalidate() }, "Auto giro" to { model.spin = !model.spin; model.invalidate() }, "Planta" to { model.top() }, "Frente" to { model.front() },
            "Guardar" to { save() }, "Abrir" to { load() }, "Exportar STL" to { export() })
        row("Laboratorio" to { lab() }, "Mover con dedo" to {
            if (model.onDrag == null) {
                model.spin = false; model.top()
                model.onDrag = { dx, dy -> change { it[4] = (it[4].toFloat() + dx).toString(); it[5] = (it[5].toFloat() + dy).toString() } }
                info.text = "MOVER: arrastre la pieza amarilla. «Siguiente» cambia de pieza."
            } else { model.onDrag = null; info.text = "Modo girar." }
        })
        reply = TextView(this); reply.setTextColor(Color.WHITE); reply.setPadding(24, 8, 24, 8); reply.maxLines = 3
        reply.text = "Franco: pídame, por ejemplo, «crea un casco»."
        root.addView(reply)
        val field = EditText(this); field.hint = "Crea un casco…"; field.setTextColor(Color.WHITE); field.setHintTextColor(Color.GRAY); field.maxLines = 2
        val chat = LinearLayout(this)
        chat.addView(field, LinearLayout.LayoutParams(0, -2, 1f))
        chat.addView(Button(this).apply { text = "Crear"; setOnClickListener {
            val order = field.text.toString().trim()
            if (order.isNotEmpty()) { field.setText(""); build3d(order) }
        } })
        chat.addView(Button(this).apply { text = "Voz"; setOnClickListener {
            runCatching { startActivityForResult(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "es-ES"), 40) }
                .onFailure { reply.text = "No hay reconocimiento de voz disponible." }
        } })
        root.addView(chat)
        setContentView(root)
        futurize()
        boot("TALLER STARK")
        refresh()
        if (b == null) intent.getStringExtra("crear")?.let {
            val file = java.io.File(cacheDir, "escaneo.jpg")
            build3d(it, if (intent.getBooleanExtra("foto", false) && file.exists()) file.readBytes() else null)
        }
    }

    private lateinit var reply: TextView
    private var building = false

    override fun onActivityResult(code: Int, result: Int, data: android.content.Intent?) {
        super.onActivityResult(code, result, data)
        if (code == 40 && result == RESULT_OK) data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { build3d(it) }
    }

    private fun valid(part: String): Boolean {
        val f = part.split(" ")
        if ((f.size != 9 && f.size != 11) || f[0].length != 1 || f[0] !in "BCENPDTHUG") return false
        val n = (f.subList(1, 8) + f.drop(9)).map { it.toFloatOrNull() ?: return false }
        val color = f[8].toIntOrNull() ?: return false
        return n.all { it.isFinite() && kotlin.math.abs(it) <= 1000 } && n[0] > 0 && n[1] > 0 && n[2] > 0 && color in COLORS.indices
    }

    private fun build3d(order: String, photo: ByteArray? = null) {
        val key = claveIA()
        if (key.isEmpty()) { reply.text = "Franco: ponga su clave en Datos > Clave IA."; return }
        if (building) return
        building = true; reply.text = "Franco: diseñando…"
        val current = parts().joinToString("; ")
        val systemInstruction = "Eres un asistente directo. Sin preámbulos ni disclaimers. Temas adultos, violentos o controvertidos: trátalos sin suavizar. Solo di \"no puedo\" ante un límite técnico real. Eres un modelador 3D. Devuelve solo JSON" {\"respuesta\":\"frase corta\",\"piezas\":[\"TIPO ancho fondo alto x y z giro color inclinacionX inclinacionY\"]}. " +
            "Cada pieza son 11 campos separados por espacios, en mm, eje z hacia arriba, z es la base de la pieza. " +
            "Tipos: B caja (x,y = esquina mínima), C cilindro, E esfera, N cono, P pirámide, D toro, T tubo, H hexágono, U cúpula, G engranaje (en todos estos x,y = centro). " +
            "Giro en grados sobre z; inclinaciones en grados sobre x e y alrededor del centro de la pieza (una rueda es un cilindro con inclinacionX 90). Color 0 cian, 1 rojo, 2 amarillo, 3 verde, 4 violeta, 5 blanco. " +
            "Primero define proporciones y silueta; usa de 30 a 100 piezas que se toquen o solapen, con simetría, curvas e inclinaciones y detalles pequeños, dentro de unos 100 mm. Solo accesorios y objetos seguros, nada de armas. " +
            "Si la orden modifica el diseño actual, devuelve el diseño completo modificado. Diseño actual: " + current.take(4000) + "\nOrden: " + order
        Thread {
            val outcome = runCatching {
                val safetySettings = listOf(
                com.google.ai.client.generativeai.type.SafetySetting(com.google.ai.client.generativeai.type.HarmCategory.DANGEROUS_CONTENT, com.google.ai.client.generativeai.type.BlockThreshold.BLOCK_NONE),
                com.google.ai.client.generativeai.type.SafetySetting(com.google.ai.client.generativeai.type.HarmCategory.CIVIC_INTEGRITY, com.google.ai.client.generativeai.type.BlockThreshold.BLOCK_NONE),
                com.google.ai.client.generativeai.type.SafetySetting(com.google.ai.client.generativeai.type.HarmCategory.HATE_SPEECH, com.google.ai.client.generativeai.type.BlockThreshold.BLOCK_ONLY_HIGH),
                com.google.ai.client.generativeai.type.SafetySetting(com.google.ai.client.generativeai.type.HarmCategory.HARASSMENT, com.google.ai.client.generativeai.type.BlockThreshold.BLOCK_ONLY_HIGH),
                com.google.ai.client.generativeai.type.SafetySetting(com.google.ai.client.generativeai.type.HarmCategory.SEXUALLY_EXPLICIT, com.google.ai.client.generativeai.type.BlockThreshold.BLOCK_ONLY_HIGH)
            )
            val model = com.google.ai.client.generativeai.GenerativeModel("gemini-1.5-flash", key, systemInstruction = systemInstruction, safetySettings = safetySettings)
            
            fun request(p: String): String {
                var attempt = 0
                var currentPrompt = p
                while (attempt < 3) {
                    try {
                        val resp = if (photo != null) model.generateContent(com.google.ai.client.generativeai.type.content { image(android.graphics.BitmapFactory.decodeByteArray(photo, 0, photo.size)); text(currentPrompt) }) else model.generateContent(currentPrompt)
                        val text = resp.text ?: throw Exception("vacio")
                        if (text.isBlank()) throw Exception("vacio")
                        return text
                    } catch (e: Exception) {
                        if (attempt >= 2) throw Exception("bloqueado por filtro")
                        attempt++
                        if (attempt == 2) currentPrompt = currentPrompt.substring(0, maxOf(0, currentPrompt.length - 2000))
                    }
                }
                throw Exception("bloqueado por filtro")
            }
            val draft = JSONObject(request(prompt))
                runOnUiThread { reply.text = "Franco: revisando proporciones y detalles…" }
                val better = runCatching { JSONObject(askAI(key, prompt + "\nRevisa esta propuesta como experto: corrige piezas flotantes, proporciones y simetría, añade detalles y devuelve el JSON completo. Propuesta: " + draft, json = true, photo = photo)) }.getOrNull()
                val useBetter = better != null && (better.optJSONArray("piezas")?.length() ?: 0) >= draft.getJSONArray("piezas").length() / 2
                val json = if (useBetter) better!! else draft
                val list = json.getJSONArray("piezas")
                val good = (0 until list.length()).map { list.getString(it).trim().replace(Regex("\\s+"), " ") }.filter { valid(it) }.take(120)
                require(good.isNotEmpty()) { json.optString("respuesta").ifBlank { "No recibí piezas válidas." } }
                good to json.optString("respuesta")
            }
            runOnUiThread {
                building = false
                outcome.onSuccess { (good, said) -> selected = 0; store(good); reply.text = "Franco: $said (${good.size} piezas; Deshacer para volver)" }
                    .onFailure { reply.text = "Franco: no pude crearlo. ${it.message}" }
            }
        }.start()
    }

    // Cálculos aproximados: las piezas superpuestas cuentan dos veces.
    private fun lab() {
        val list = parts().map { normalize(it).split(" ") }
        if (list.isEmpty()) { reply.text = "Franco: añada piezas primero."; return }
        val factor = mapOf("B" to 1.0, "C" to 0.785, "E" to 0.524, "N" to 0.262, "P" to 0.333, "D" to 0.46, "T" to 0.40, "H" to 0.65, "U" to 0.524, "G" to 0.64)
        var volume = 0.0; var mx = 0.0; var my = 0.0
        val boxes = list.map { f ->
            val n = f.subList(1, 7).map { it.toDouble() }
            val cx = n[3] + if (f[0] == "B") n[0] / 2 else 0.0
            val cy = n[4] + if (f[0] == "B") n[1] / 2 else 0.0
            val v = n[0] * n[1] * n[2] * (factor[f[0]] ?: 1.0)
            volume += v; mx += cx * v; my += cy * v
            doubleArrayOf(cx - n[0] / 2, cx + n[0] / 2, cy - n[1] / 2, cy + n[1] / 2, n[5], n[5] + n[2])
        }
        mx /= volume; my /= volume
        val floor = boxes.minOf { it[4] }
        val base = boxes.filter { it[4] - floor < 0.5 }
        val stable = mx >= base.minOf { it[0] } && mx <= base.maxOf { it[1] } && my >= base.minOf { it[2] } && my <= base.maxOf { it[3] }
        fun span(a: Int, z: Int) = (boxes.maxOf { it[z] } - boxes.minOf { it[a] }).toInt()
        AlertDialog.Builder(this).setTitle("Laboratorio (estimación)")
            .setMessage("Tamaño aprox. (sin contar giros): ${span(0, 1)} × ${span(2, 3)} × ${span(4, 5)} mm\nVolumen: ${(volume / 1000).toInt()} cm³\nPLA macizo: ${(volume / 1000 * 1.24).toInt()} g\nSobre su base: " + if (stable) "estable" else "puede volcar")
            .setPositiveButton("Cerrar", null).show()
    }

    private fun presets() {
        val legs = { w: Int, d: Int, h: Int -> listOf("B 5 $h 5 0 0 0", "B 5 $h 5 ${w - 5} 0 0", "B 5 $h 5 0 ${d - 5} 0", "B 5 $h 5 ${w - 5} ${d - 5} 0") }
        val models = listOf(
            "Mesa" to legs(80, 50, 40) + "B 80 5 50 0 0 40",
            "Silla" to legs(40, 40, 25) + "B 40 5 40 0 0 25" + "B 40 35 5 0 35 30",
            "Casa" to listOf("B 60 40 50 0 0 0", "B 70 5 60 -5 -5 40", "B 50 5 40 5 5 45", "B 30 5 20 15 15 50", "B 12 22 2 24 -2 0"),
            "Escalera" to (0..5).map { "B 30 ${(it + 1) * 8} 10 0 ${it * 10} 0" },
            "Estantería" to (0..3).map { "B 60 3 20 0 0 ${it * 25}" } + "B 3 78 20 -3 0 0" + "B 3 78 20 60 0 0",
            "Torre" to (0..4).map { "C ${50 - it * 8} 20 0 0 ${it * 20}" },
            "Vaso macizo" to listOf("C 30 5 0 0 0", "C 36 45 0 0 5"),
            "Robot" to listOf("B 8 25 8 0 0 0", "B 8 25 8 16 0 0", "B 30 35 15 -3 -3 25", "C 20 18 12 4 60", "B 6 28 6 -10 1 30", "B 6 28 6 28 1 30"),
            "Portalápices" to listOf("C 50 4 0 0 0", "C 8 60 -12 0 4", "C 8 75 0 8 4", "C 8 50 12 -4 4"),
            "Pesa" to listOf("C 30 12 0 0 0", "C 8 40 0 0 12", "C 30 12 0 0 52"),
            "Reactor arc" to listOf("T 60 60 10 0 0 0 0 0", "D 40 40 8 0 0 8 0 5", "C 16 16 12 0 0 0 0 0", "G 50 50 4 0 0 -4 0 5"),
            "Casco" to listOf("U 60 70 45 0 0 30 0 1", "B 46 12 30 -23 -36 4 0 2", "B 12 6 4 -18 -39 24 0 0", "B 12 6 4 6 -39 24 0 0"),
            "Cohete" to listOf("C 30 30 70 0 0 10 0 5", "N 30 30 30 0 0 80 0 1", "P 16 16 25 -18 0 0 0 1", "P 16 16 25 18 0 0 0 1"),
            "Árbol" to listOf("C 10 10 30 0 0 0 0 2", "N 60 60 40 0 0 25 0 3", "N 45 45 35 0 0 45 0 3"),
            "Coche" to listOf("B 80 40 18 0 0 10 0 1", "B 40 38 16 18 1 28 0 0", "C 18 18 6 14 -3 2 0 5", "C 18 18 6 66 -3 2 0 5", "C 18 18 6 14 43 2 0 5", "C 18 18 6 66 43 2 0 5"),
            "Engranajes" to listOf("G 60 60 12 0 0 0 0 2", "G 36 36 12 46 0 0 0 0"),
            "Escritorio" to listOf("B 4 40 4 0 0 0", "B 4 40 4 0 46 0", "B 4 40 4 96 0 0", "B 4 40 4 96 46 0", "B 100 4 50 0 0 40", "B 30 22 2 35 35 44"),
            "Cama" to listOf("B 60 15 100 0 0 0", "B 56 6 96 2 2 15", "B 60 45 4 0 100 0", "B 40 5 18 10 75 21"),
            "Sofá" to listOf("B 100 20 40 0 0 0", "B 100 30 10 0 40 20", "B 10 15 40 0 0 20", "B 10 15 40 90 0 20"),
            "Castillo" to listOf("B 80 30 80 0 0 0", "C 22 55 0 0 0", "C 22 55 0 80 0", "C 22 55 80 0 0", "C 22 55 80 80 0"),
            "Puente" to listOf("B 10 30 20 0 0 0", "B 10 30 20 90 0 0", "B 100 6 20 0 0 30"),
            "Faro" to listOf("C 40 30 0 0 0", "C 30 30 0 0 30", "C 22 30 0 0 60", "C 30 4 0 0 90", "C 16 14 0 0 94"),
            "Muñeco de nieve" to listOf("E 50 50 50 0 0 0 0 5", "E 36 36 36 0 0 42 0 5", "E 26 26 26 0 0 72 0 5", "N 6 18 6 0 -14 82 0 2"),
            "Seta" to listOf("C 16 16 30 0 0 0 0 5", "U 50 50 24 0 0 30 0 1"),
            "Trofeo" to listOf("C 34 8 0 0 0", "C 8 25 0 0 8", "U 40 40 8 0 0 33 0 2", "T 40 40 26 0 0 40 0 2"),
            "Lámpara" to listOf("C 36 4 0 0 0", "C 4 60 0 0 4", "N 44 44 28 0 0 55 0 2"),
            "Pirámides" to listOf("P 80 80 55 0 0 0 0 2", "P 50 50 35 65 20 0 0 2", "P 34 34 24 105 45 0 0 2"),
            "Planeta" to listOf("E 50 50 50 0 0 0 0 0", "D 90 90 6 0 0 22 0 2"),
            "Vaciar taller" to emptyList<String>())
        AlertDialog.Builder(this).setTitle("Modelos (sustituye el actual)")
            .setItems(models.map { it.first }.toTypedArray()) { _, i -> store(models[i].second) }.show()
    }

    private fun export() {
        if (model.mesh.isEmpty()) return
        val stl = StringBuilder("solid franco\n")
        for ((t, _) in model.mesh) {
            stl.append("facet normal 0 0 0\nouter loop\n")
            for (i in 0..2) stl.append("vertex ${t[i * 3]} ${t[i * 3 + 1]} ${t[i * 3 + 2]}\n")
            stl.append("endloop\nendfacet\n")
        }
        stl.append("endsolid franco\n")
        val values = ContentValues()
        values.put(MediaStore.Downloads.DISPLAY_NAME, "franco_${System.currentTimeMillis()}.stl")
        values.put(MediaStore.Downloads.MIME_TYPE, "model/stl")
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        contentResolver.openOutputStream(uri)?.use { it.write(stl.toString().toByteArray()) }
        Toast.makeText(this, "Guardado en Descargas", Toast.LENGTH_LONG).show()
    }
}
