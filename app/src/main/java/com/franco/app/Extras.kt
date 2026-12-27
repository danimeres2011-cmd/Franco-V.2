package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.text.util.Linkify
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private fun Activity.message(title: String, text: String) {
    val view = TextView(this)
    view.setPadding(40, 20, 40, 20)
    view.autoLinkMask = Linkify.WEB_URLS
    view.text = text
    view.setTextIsSelectable(true)
    val scroll = android.widget.ScrollView(this)
    scroll.addView(view)
    AlertDialog.Builder(this).setTitle(title).setView(scroll).setPositiveButton("Cerrar", null).show()
}

fun Activity.research(topic: String) {
    val key = claveIA()
    if (topic.isBlank() || key.isEmpty()) { message("Investigar", "Escriba el tema y ponga antes su clave IA."); return }
    android.widget.Toast.makeText(this, "Investigando…", android.widget.Toast.LENGTH_LONG).show()
    Thread {
        val result = try {
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject()
                    .put("text", "Investiga en la web y compara al menos tres fuentes y redacta en español un informe corto con conclusiones, señalando dudas o contradicciones: " + topic)))))
                .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent").openConnection() as HttpURLConnection
            c.doOutput = true
            c.connectTimeout = 20000
            c.readTimeout = 90000
            c.setRequestProperty("x-goog-api-key", key)
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            require(c.responseCode == 200) { "Error " + c.responseCode + ". La búsqueda puede no estar en su cuota gratuita." }
            val candidate = JSONObject(c.inputStream.bufferedReader().readText()).getJSONArray("candidates").getJSONObject(0)
            val parts = candidate.getJSONObject("content").getJSONArray("parts")
            val answer = (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
            val chunks = candidate.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks") ?: JSONArray()
            val sources = (0 until chunks.length()).mapNotNull { chunks.getJSONObject(it).optJSONObject("web") }
                .joinToString("\n") { "• " + it.optString("title") + " " + it.optString("uri") }
            answer + "\n\nFuentes:\n" + sources.ifEmpty { "No se recibieron fuentes; verifique la respuesta." }
        } catch (e: Exception) {
            "No pude investigar: " + e.message
        }
        runOnUiThread { if (!isFinishing) message(topic, result) }
    }.start()
}

fun Activity.routines(run: (String) -> Boolean) {
    val prefs = getSharedPreferences("franco", 0)
    val all = JSONObject(prefs.getString("routines", "{}").orEmpty())
    val names = all.keys().asSequence().toList()
    AlertDialog.Builder(this).setTitle("Rutinas").setItems((names + "+ Nueva rutina").toTypedArray()) { _, i ->
        if (i < names.size) {
            for (order in all.getString(names[i]).split(";")) if (order.isNotBlank()) run(order.trim())
        } else {
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            val name = EditText(this)
            name.hint = "Nombre"
            val orders = EditText(this)
            orders.hint = "linterna; temporizador 5"
            box.addView(name)
            box.addView(orders)
            AlertDialog.Builder(this).setTitle("Órdenes separadas por ;").setView(box).setPositiveButton("Guardar") { _, _ ->
                if (name.text.isNotBlank()) prefs.edit().putString("routines", all.put(name.text.toString(), orders.text.toString()).toString()).apply()
            }.show()
        }
    }.show()
}
