package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** Texto -> piezas 3D. Comprueba geometría y estabilidad estática; no es una validación física real. */
class ConstructorActivity : Activity() {
    private lateinit var model: Model
    private lateinit var info: TextView
    private var diseno: JSONObject? = null
    private var separacion = 0f
    private var elegida = -1
    private var ocupado = false
    private val densidades = mapOf("acero" to 7850.0, "aluminio" to 2700.0, "cobre" to 8960.0, "madera" to 600.0, "plástico" to 1200.0, "vidrio" to 2500.0, "goma" to 1100.0)
    private val prefs by lazy { getSharedPreferences("franco", MODE_PRIVATE) }

    private fun piezas(d: JSONObject) = d.getJSONArray("piezas").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun v(p: JSONObject, k: String) = p.getDouble(k).toFloat()

    private fun masa(p: JSONObject): Double {
        val caja = p.getDouble("dx") * p.getDouble("dy") * p.getDouble("dz") / 1e9
        val forma = when (p.optString("forma")) { "cilindro" -> PI / 4; "esfera" -> PI / 6; else -> 1.0 }
        return caja * forma * (densidades[p.optString("material").lowercase()] ?: 1000.0)
    }

    private fun comprobar(d: JSONObject): List<String> {
        val p = piezas(d)
        val fallos = mutableListOf<String>()
        if (p.isEmpty() || p.size > 60) return listOf("Debe haber entre 1 y 60 piezas")
        if (p.any { q -> listOf("dx", "dy", "dz").any { q.getDouble(it) <= 0 || q.getDouble(it) > 10000 } }) return listOf("Hay dimensiones no válidas")
        fun toca(a: JSONObject, b: JSONObject) = listOf("x" to "dx", "y" to "dy", "z" to "dz").all { (c, s) -> abs(v(a, c) - v(b, c)) <= (v(a, s) + v(b, s)) / 2 + 1 }
        val unidas = mutableSetOf(0)
        var antes = 0
        while (antes != unidas.size) { antes = unidas.size; for (i in p.indices) if (i !in unidas && unidas.any { toca(p[i], p[it]) }) unidas.add(i) }
        for (i in p.indices) if (i !in unidas) fallos.add("La pieza «${p[i].optString("nombre")}» queda suelta")
        val suelo = p.minOf { v(it, "z") - v(it, "dz") / 2 }
        val apoyos = p.filter { v(it, "z") - v(it, "dz") / 2 <= suelo + 1 }
        val total = p.sumOf { masa(it) }
        for ((c, s) in listOf("x" to "dx", "y" to "dy")) {
            val centro = p.sumOf { masa(it) * v(it, c) } / total
            if (centro < apoyos.minOf { v(it, c) - v(it, s) / 2 } || centro > apoyos.maxOf { v(it, c) + v(it, s) / 2 }) fallos.add("Volcaría: centro de masa fuera de los apoyos en $c")
        }
        return fallos
    }

    private fun malla(p: JSONObject, color: Int, sep: Float, centro: FloatArray): List<Pair<FloatArray, Int>> {
        val c = floatArrayOf(v(p, "x"), v(p, "y"), v(p, "z"))
        for (i in 0..2) c[i] += (c[i] - centro[i]) * sep
        val r = floatArrayOf(v(p, "dx") / 2, v(p, "dy") / 2, v(p, "dz") / 2)
        val caras = mutableListOf<Pair<FloatArray, Int>>()
        fun tri(a: FloatArray, b: FloatArray, d: FloatArray) { caras.add(floatArrayOf(*a, *b, *d) to color) }
        fun cuad(a: FloatArray, b: FloatArray, d: FloatArray, e: FloatArray) { tri(a, b, d); tri(a, d, e) }
        fun punto(x: Float, y: Float, z: Float) = floatArrayOf(c[0] + x * r[0], c[1] + y * r[1], c[2] + z * r[2])
        when (p.optString("forma")) {
            "cilindro" -> {
                val eje = when (p.optString("eje")) { "x" -> 0; "y" -> 1; else -> 2 }
                fun q(a: Double, h: Float): FloatArray {
                    val u = FloatArray(3); u[eje] = h; u[(eje + 1) % 3] = cos(a).toFloat(); u[(eje + 2) % 3] = sin(a).toFloat()
                    return punto(u[0], u[1], u[2])
                }
                for (i in 0 until 32) {
                    val a = i * PI / 16; val b = (i + 1) * PI / 16
                    cuad(q(a, -1f), q(b, -1f), q(b, 1f), q(a, 1f))
                    for (h in listOf(-1f, 1f)) { val m = FloatArray(3); m[eje] = h; tri(punto(m[0], m[1], m[2]), q(a, h), q(b, h)) }
                }
            }
            "esfera" -> {
                fun q(i: Int, j: Int): FloatArray {
                    val t = PI * j / 12; val f = PI * i / 12
                    return punto((sin(t) * cos(f)).toFloat(), (sin(t) * sin(f)).toFloat(), cos(t).toFloat())
                }
                for (i in 0 until 24) for (j in 0 until 12) cuad(q(i, j), q(i + 1, j), q(i + 1, j + 1), q(i, j + 1))
            }
            else -> {
                for (e in 0..2) for (lado in listOf(-1f, 1f)) {
                    fun q(a: Float, b: Float): FloatArray { val u = FloatArray(3); u[e] = lado; u[(e + 1) % 3] = a; u[(e + 2) % 3] = b; return punto(u[0], u[1], u[2]) }
                    cuad(q(-1f, -1f), q(1f, -1f), q(1f, 1f), q(-1f, 1f))
                }
            }
        }
        return caras
    }

    private fun pintar() {
        val d = diseno ?: return
        val p = piezas(d)
        val centro = FloatArray(3) { i -> p.map { v(it, listOf("x", "y", "z")[i]) }.average().toFloat() }
        model.mesh = p.indices.flatMap { i ->
            val color = if (i == elegida) Color.YELLOW else runCatching { Color.parseColor(p[i].optString("color")) }.getOrDefault(Color.GRAY)
            malla(p[i], color, separacion, centro)
        }
        model.invalidate()
    }

    private fun ficha() {
        val d = diseno ?: return
        val p = piezas(d)
        val nombres = p.mapIndexed { i, q -> "${i + 1}. ${q.optString("nombre")}" }.toTypedArray()
        val resumen = "${d.optString("descripcion")}\n${p.size} piezas · masa estimada ${"%.2f".format(p.sumOf { masa(it) })} kg (piezas macizas, densidades aproximadas)\n\nMontaje: ${d.optString("montaje")}"
        AlertDialog.Builder(this).setTitle(d.optString("nombre")).setItems(nombres) { _, i ->
            elegida = i; pintar()
            val q = p[i]
            info.text = "${nombres[i]}: ${q.optString("funcion")}\n${q.optString("material")} · ${q.optDouble("dx")}×${q.optDouble("dy")}×${q.optDouble("dz")} mm · ${"%.3f".format(masa(q))} kg"
        }.setPositiveButton("Resumen") { _, _ -> AlertDialog.Builder(this).setMessage(resumen).setPositiveButton("Cerrar", null).show() }.show()
    }

    // Resistencias orientativas en MPa; varían mucho según la calidad real del material
    private val resistencias = mapOf("acero" to 250.0, "aluminio" to 100.0, "cobre" to 70.0, "madera" to 30.0, "plástico" to 40.0, "vidrio" to 50.0, "goma" to 5.0)

    private fun guardar(d: JSONObject) {
        val h = versiones().put(d)
        while (h.length() > 20) h.remove(0)
        prefs.edit().putString("disenos_ia", h.toString()).apply()
    }

    private fun material() {
        val d = diseno
        if (d == null || elegida < 0) { info.text = "Primero elija una pieza en «Piezas y ficha»."; return }
        val nombres = densidades.keys.toTypedArray()
        AlertDialog.Builder(this).setTitle("Material de la pieza").setItems(nombres) { _, i ->
            val q = piezas(d)[elegida]
            q.put("material", nombres[i]); guardar(d)
            info.text = "${q.optString("nombre")}: ${nombres[i]} · ${"%.3f".format(masa(q))} kg · ${densidades[nombres[i]]} kg/m³"
        }.show()
    }

    private fun ensayo() {
        val d = diseno ?: run { info.text = "Primero cree un diseño."; return }
        val campo = EditText(this).apply { hint = "Carga en kg"; inputType = android.text.InputType.TYPE_CLASS_NUMBER }
        AlertDialog.Builder(this).setTitle("Ensayo calculado").setView(campo).setPositiveButton("Calcular") { _, _ ->
            val carga = campo.text.toString().toDoubleOrNull() ?: 0.0
            val p = piezas(d)
            val suelo = p.minOf { v(it, "z") - v(it, "dz") / 2 }
            val apoyos = p.filter { v(it, "z") - v(it, "dz") / 2 <= suelo + 1 }
            val area = apoyos.sumOf { it.getDouble("dx") * it.getDouble("dy") * if (it.optString("forma") == "caja") 1.0 else PI / 4 }
            val total = p.sumOf { masa(it) }
            val tension = (total + carga) * 9.81 / area
            val limite = apoyos.minOf { resistencias[it.optString("material").lowercase()] ?: 5.0 }
            val vuelco = listOf("x" to "dx", "y" to "dy").minOf { (c, s) ->
                val cm = p.sumOf { masa(it) * v(it, c) } / total
                val margen = minOf(cm - apoyos.minOf { v(it, c) - v(it, s) / 2 }, apoyos.maxOf { v(it, c) + v(it, s) / 2 } - cm)
                val alto = p.sumOf { masa(it) * v(it, "z") } / total - suelo
                Math.toDegrees(atan2(margen, alto))
            }
            val informe = "Carga: $carga kg · Peso propio: ${"%.2f".format(total)} kg\n" +
                "Compresión en apoyos: ${"%.4f".format(tension)} MPa (límite orientativo $limite)\n" +
                "Factor de seguridad: ${"%.0f".format(limite / tension)}\n" +
                "Vuelca al inclinar unos ${"%.0f".format(maxOf(0.0, vuelco))}° (sin la carga)\n\n" +
                "No calcula flexión, pandeo ni uniones. Es una estimación, no un ensayo real."
            AlertDialog.Builder(this).setTitle("Resultado").setMessage(informe).setPositiveButton("Cerrar", null).show()
            registrar(this, "Ensayo ${d.optString("nombre")}: $carga kg, factor ${"%.0f".format(limite / tension)}")
        }.show()
    }

    /** Caída en cámara lenta: cajas envolventes, sin uniones, giro ni rebote. */
    private fun gravedad() {
        val original = diseno ?: return
        if (ocupado) return
        ocupado = true
        val copia = JSONObject(original.toString())
        val p = piezas(copia)
        val vel = DoubleArray(p.size)
        val caidas = mutableSetOf<Int>()
        val paso = object : Runnable {
            override fun run() {
                var moviendo = false
                for (i in p.indices.sortedBy { p[it].getDouble("z") }) {
                    val a = p[i]
                    val medio = a.getDouble("dz") / 2
                    var suelo = 0.0
                    for (j in p.indices) {
                        val b = p[j]
                        val debajo = j != i && b.getDouble("z") < a.getDouble("z") &&
                            listOf("x" to "dx", "y" to "dy").all { (c, t) -> abs(a.getDouble(c) - b.getDouble(c)) < (a.getDouble(t) + b.getDouble(t)) / 2 - 0.5 }
                        if (debajo) suelo = max(suelo, b.getDouble("z") + b.getDouble("dz") / 2)
                    }
                    val base = a.getDouble("z") - medio
                    if (base > suelo + 0.5) {
                        vel[i] += 981 * 0.03
                        a.put("z", max(suelo, base - vel[i] * 0.03) + medio)
                        caidas.add(i)
                        moviendo = true
                    } else vel[i] = 0.0
                }
                diseno = copia
                pintar()
                diseno = original
                if (moviendo && !isFinishing) model.postDelayed(this, 30) else {
                    ocupado = false
                    info.text = if (caidas.isEmpty()) "Gravedad: ninguna pieza cae." else
                        "Sin uniones caerían: " + caidas.joinToString { p[it].optString("nombre") } + ". El diseño no se ha cambiado."
                }
            }
        }
        model.post(paso)
    }

    private fun versiones() = JSONArray(prefs.getString("disenos_ia", "[]"))

    private fun recuperar() {
        val h = versiones()
        val lista = (h.length() - 1 downTo 0).map { h.getJSONObject(it) }
        AlertDialog.Builder(this).setTitle("Versiones guardadas").setItems(lista.map { it.optString("nombre") }.toTypedArray()) { _, i ->
            diseno = lista[i]; elegida = -1; pintar(); info.text = "Recuperado: ${lista[i].optString("nombre")}"
        }.show()
    }

    private fun crear(pedido: String) {
        val clave = claveIA()
        if (clave.isEmpty()) { info.text = "Configure la clave de IA en ⚙."; return }
        if (ocupado || pedido.isBlank()) return
        ocupado = true; info.text = "Diseñando…"
        val base = diseno?.toString() ?: "ninguno"
        Thread {
            var fallos = ""
            var mejor: JSONObject? = null
            var problemas = listOf("sin respuesta")
            var intento = 0
            val fin = System.currentTimeMillis() + 150_000
            val error = runCatching {
                while (problemas.isNotEmpty() && !isFinishing) {
                    intento++
                    val n = intento
                    runOnUiThread { info.text = "Intento $n de 4…" }
                    val d = JSONObject(askAI(clave, "Eres ingeniero. Petición: $pedido. Diseño actual (modifícalo si piden mejorar): $base. Errores a corregir: $fallos. " +
                        "Haz el modelo realista: entre 25 y 60 piezas. Si es un mecanismo o láser, integra partes móviles, fuentes de energía, lentes o emisores. Usa materiales según dificultad: 'fácil' (madera, plástico, metal común), 'difícil' (titanio, fibra carbono, materiales exóticos). Colores naturales. Devuelve solo JSON {nombre,descripcion,montaje,piezas:[{nombre,funcion,forma:caja|cilindro|esfera,eje:x|y|z,x,y,z,dx,dy,dz,material,color:#RRGGBB}]}. " +
                        "Medidas en mm, x y z es el centro, Z es arriba, suelo en z=0, dx dy dz son tamaños totales, las piezas deben tocarse. Materiales: ${densidades.keys.joinToString()}. Si el diseño es un mecanismo o láser, define claramente su función y piezas clave.", json = true))
                    val f = comprobar(d)
                    if (mejor == null || f.size < problemas.size) { mejor = d; problemas = f }
                    fallos = f.joinToString("; ")
                }
            }.exceptionOrNull()
            runOnUiThread {
                ocupado = false
                val d = mejor
                if (d == null) info.text = "No se pudo diseñar: ${error?.message}"
                else {
                    diseno = d; elegida = -1; pintar();
                    // Guardado automático para acceso desde Taller 3D (vínculo de datos)
                    val f = org.json.JSONArray(prefs.getString("disenos_ia", "[]")); f.put(d); prefs.edit().putString("disenos_ia", f.toString()).apply()
                    guardar(d)
                    info.text = "${d.optString("nombre")} · $intento intento(s)\n" +
                        if (problemas.isEmpty()) "✔ Geometría unida y estable en reposo (no probado físicamente)" else "✘ ${problemas.joinToString("; ")}"
                }
            }
        }.start()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        model = Model(this).apply { holograma = false }
        info = TextView(this).apply { setTextColor(Tema.AZUL); setPadding(32, 20, 32, 20); text = "Describa lo que quiere construir." }
        val pedir = EditText(this).apply { hint = "Ej.: un carro con cuatro ruedas"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        fun fila(vararg botones: Pair<String, () -> Unit>) = LinearLayout(this).apply {
            for ((n, f) in botones) addView(Button(context).apply { text = n; isAllCaps = false; setOnClickListener { f() } }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val barra = SeekBar(this).apply {
            max = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, x: Int, u: Boolean) { separacion = x / 60f; pintar() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Tema.FONDO); fitsSystemWindows = true
            addView(info); addView(model, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(TextView(context).apply { text = "Despiece"; setTextColor(Color.WHITE); setPadding(32, 0, 0, 0) }); addView(barra)
            addView(pedir)
            addView(fila("Crear mientras hago otra cosa" to {
                val texto = pedir.text.toString()
                if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) {
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 5)
                    info.text = "Permita las notificaciones y vuelva a tocar el botón."
                } else if (texto.isNotBlank()) {
                    startForegroundService(android.content.Intent(this@ConstructorActivity, TareaService::class.java).putExtra("pedido", texto))
                    info.text = "Trabajando en segundo plano. Le avisaré al terminar."
                }
            }))
            addView(fila("Crear / mejorar" to { crear(pedir.text.toString()) }, "Piezas y ficha" to { ficha() }))
            addView(fila("Cambiar material" to { material() }, "Ensayo de carga" to { ensayo() }, "Gravedad" to { gravedad() }))
            addView(fila("Versiones" to { recuperar() }, "Nuevo" to { diseno = null; model.mesh = emptyList(); model.invalidate(); info.text = "Describa lo que quiere construir." }))
        })
        intent.getStringExtra("pedido")?.let { pedir.setText(it); crear(it) }
        intent.getStringExtra("abrir")?.let { nombre ->
            val h = versiones()
            val d = (h.length() - 1 downTo 0).map { h.getJSONObject(it) }.firstOrNull { it.optString("nombre", "Diseño") == nombre }
            if (d != null) {
                diseno = d
                pintar()
                val fallos = comprobar(d)
                info.text = nombre + "\n" + if (fallos.isEmpty()) "✔ Geometría unida y estable en reposo" else "✘ " + fallos.joinToString("; ")
            }
        }
    }
}
