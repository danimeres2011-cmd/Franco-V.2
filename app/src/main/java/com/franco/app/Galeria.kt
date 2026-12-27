package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

private fun Activity.carpeta() = File(filesDir, "escaneos").apply { mkdirs() }

// Guarda foto y ficha; conserva los 30 últimos.
fun Activity.guardarEscaneo(foto: Bitmap, ficha: String) {
    runCatching {
        val id = System.currentTimeMillis().toString()
        File(carpeta(), "$id.jpg").outputStream().use { foto.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        File(carpeta(), "$id.txt").writeText(ficha)
        carpeta().listFiles { f -> f.extension == "jpg" }.orEmpty().sortedByDescending { it.name }.drop(30)
            .forEach { it.delete(); File(carpeta(), it.nameWithoutExtension + ".txt").delete() }
    }
}

fun Activity.borrarGaleria() { carpeta().listFiles().orEmpty().forEach { it.delete() } }

fun Activity.galeria() {
    val fotos = carpeta().listFiles { f -> f.extension == "jpg" }.orEmpty().sortedByDescending { it.name }
    val lista = LinearLayout(this)
    lista.orientation = LinearLayout.VERTICAL
    lista.setPadding(32, 16, 32, 16)
    for (f in fotos) {
        val imagen = ImageView(this)
        imagen.adjustViewBounds = true
        imagen.setImageBitmap(BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 }))
        lista.addView(imagen, LinearLayout.LayoutParams(-1, 500))
        val texto = TextView(this)
        texto.text = runCatching { File(carpeta(), f.nameWithoutExtension + ".txt").readText() }.getOrDefault("")
        texto.setTextIsSelectable(true)
        texto.setPadding(0, 8, 0, 32)
        lista.addView(texto)
    }
    val scroll = ScrollView(this)
    scroll.addView(lista)
    AlertDialog.Builder(this).setTitle(if (fotos.isEmpty()) "Sin escaneos todavía" else "Galería de escaneos")
        .setView(scroll).setPositiveButton("Cerrar", null).show()
}
