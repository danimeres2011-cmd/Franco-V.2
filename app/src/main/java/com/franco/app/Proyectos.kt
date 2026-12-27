package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.widget.EditText
import org.json.JSONObject

private fun Activity.store() = getSharedPreferences("franco", 0)
private fun Activity.all() = JSONObject(store().getString("projects", "{}").orEmpty())
private fun Activity.keep(o: JSONObject) { store().edit().putString("projects", o.toString()).apply() }

private fun Activity.write(title: String, done: (String) -> Unit) {
    val field = EditText(this)
    AlertDialog.Builder(this).setTitle(title).setView(field)
        .setPositiveButton("Guardar") { _, _ -> val t = field.text.toString().trim(); if (t.isNotEmpty()) done(t) }.show()
}

fun Activity.projects() {
    val names = all().keys().asSequence().toList()
    val items = (names + "+ Nuevo proyecto").toTypedArray()
    AlertDialog.Builder(this).setTitle("Proyectos").setItems(items) { _, i ->
        if (i == names.size) write("Nombre del proyecto") { name ->
            val o = all(); if (!o.has(name)) o.put(name, ""); keep(o); openProject(name)
        } else openProject(names[i])
    }.show()
}

private fun Activity.openProject(name: String) {
    store().edit().putString("project", name).apply()
    val notes = all().optString(name)
    AlertDialog.Builder(this).setTitle(name + " (activo)").setMessage(notes.ifEmpty { "Sin notas." })
        .setPositiveButton("Añadir nota") { _, _ ->
            write("Nota") { note -> val o = all(); o.put(name, o.optString(name) + "• " + note + "\n"); keep(o); openProject(name) }
        }
        .setNeutralButton("Compartir") { _, _ ->
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, name + "\n" + notes), "Compartir"))
        }
        .setNegativeButton("Borrar") { _, _ ->
            AlertDialog.Builder(this).setTitle("¿Borrar " + name + "?").setNegativeButton("No", null).setPositiveButton("Sí") { _, _ ->
                val o = all(); o.remove(name); keep(o); store().edit().remove("project").apply()
            }.show()
        }.show()
}

fun Activity.projectContext(): String {
    val name = store().getString("project", "").orEmpty()
    return if (name.isEmpty()) "" else " Proyecto activo: " + name + ". Notas: " + all().optString(name).takeLast(2000)
}
