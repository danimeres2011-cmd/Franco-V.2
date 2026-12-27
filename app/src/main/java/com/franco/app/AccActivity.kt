package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject

/** Franco ACC: funciones creadas por la IA que se ejecutan aisladas, sin red ni acceso al móvil. */
class AccActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var info: TextView
    private lateinit var wish: EditText
    private var current = ""
    private var busy = false
    private val prefs by lazy { getSharedPreferences("franco_acc", MODE_PRIVATE) }

    private fun all() = JSONObject(prefs.getString("funciones", "{}").orEmpty())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.blockNetworkLoads = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        info = TextView(this)
        info.setTextColor(Color.CYAN)
        info.setPadding(32, 20, 32, 20)
        info.text = "FRANCO ACC · pida una función nueva"
        wish = EditText(this)
        wish.hint = "Ej.: un cronómetro con vueltas"
        wish.setTextColor(Color.WHITE)
        wish.setHintTextColor(Color.GRAY)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.rgb(5, 11, 24))
        root.addView(info)
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(wish)
        val bar = LinearLayout(this)
        fun button(name: String, action: () -> Unit) {
            val v = Button(this)
            v.text = name
            v.isAllCaps = false
            v.setOnClickListener { action() }
            bar.addView(v, LinearLayout.LayoutParams(0, -2, 1f))
        }
        button("Crear") { build(false) }
        button("Mejorar esta") { build(true) }
        button("Mis funciones") { list() }
        button("Borrar") { delete() }
        root.addView(bar)
        setContentView(root)
    }

    private fun open(name: String) {
        val html = all().optString(name)
        if (html.isEmpty()) return
        current = name
        info.text = name
        web.loadDataWithBaseURL("https://acc" + Math.abs(name.hashCode()) + ".franco/", html, "text/html", "utf-8", null)
    }

    private fun build(improve: Boolean) {
        val order = wish.text.toString().trim()
        val key = claveIA()
        if (busy || order.isEmpty()) return
        if (key.isEmpty()) { info.text = "Ponga antes su clave IA en Franco."; return }
        if (improve && current.isEmpty()) { info.text = "Abra primero una función."; return }
        val name = current
        val old = if (improve) all().optString(name) else ""
        busy = true
        info.text = "Programando…"
        Thread {
            val result = runCatching {
                val answer = askAI(key, "Crea una mini aplicación en un solo archivo HTML con CSS y JavaScript, en español, " +
                    "para pantalla de móvil, fondo oscuro, estilo futurista azul con animaciones suaves. Sin recursos externos ni internet. " +
                    "Si guarda datos usa localStorage. Debe funcionar de verdad. Devuelve solo JSON {\"nombre\":\"\",\"html\":\"\"}. " +
                    "Petición: " + order + (if (old.isEmpty()) "" else ". Modifica este código conservando lo que funciona: " + old), json = true)
                val json = JSONObject(answer)
                require(json.getString("html").contains("<")) { "Respuesta vacía" }
                json
            }
            runOnUiThread {
                busy = false
                val json = result.getOrNull()
                if (json == null) {
                    info.text = "No pude crearla: " + result.exceptionOrNull()?.message
                } else {
                    val title = if (improve) name else json.optString("nombre").ifBlank { order.take(30) }
                    val data = all()
                    if (improve) data.put(title + " (anterior)", old)
                    data.put(title, json.getString("html"))
                    prefs.edit().putString("funciones", data.toString()).apply()
                    wish.setText("")
                    open(title)
                }
            }
        }.start()
    }

    private fun list() {
        val names = all().keys().asSequence().toList()
        AlertDialog.Builder(this).setTitle(if (names.isEmpty()) "Aún no hay funciones" else "Mis funciones")
            .setItems(names.toTypedArray()) { _, i -> open(names[i]) }.show()
    }

    private fun delete() {
        if (current.isEmpty()) return
        AlertDialog.Builder(this).setTitle("¿Borrar " + current + "?").setNegativeButton("No", null)
            .setPositiveButton("Sí") { _, _ ->
                val data = all()
                data.remove(current)
                prefs.edit().putString("funciones", data.toString()).apply()
                current = ""
                web.loadUrl("about:blank")
                info.text = "FRANCO ACC · pida una función nueva"
            }.show()
    }
}
