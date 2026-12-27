package com.franco.app

import android.app.Activity
import android.content.Intent
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.view.KeyEvent
import java.time.LocalDate
import java.time.LocalTime

private fun calculate(text: String): Double? {
    val s = text.replace(" ", "").replace("por", "*").replace("x", "*").replace("entre", "/").replace("más", "+").replace("menos", "-").replace(',', '.')
    var i = 0
    fun number(): Double {
        if (s[i] == '-') { i++; return -number() }
        val start = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        return s.substring(start, i).toDouble()
    }
    fun term(): Double { var v = number(); while (i < s.length && (s[i] == '*' || s[i] == '/')) { val op = s[i++]; val n = number(); v = if (op == '*') v * n else v / n }; return v }
    return try { var v = term(); while (i < s.length && (s[i] == '+' || s[i] == '-')) { val op = s[i++]; val n = term(); v = if (op == '+') v + n else v - n }; if (i == s.length) v else null } catch (e: Exception) { null }
}

private val units = mapOf("km a metros" to 1000.0, "metros a km" to 0.001, "metros a cm" to 100.0, "cm a metros" to 0.01, "cm a mm" to 10.0, "mm a cm" to 0.1, "pulgadas a mm" to 25.4, "mm a pulgadas" to 0.0393701, "yardas a metros" to 0.9144, "metros a yardas" to 1.09361, "toneladas a kg" to 1000.0, "kg a gramos" to 1000.0, "gramos a kg" to 0.001, "litros a ml" to 1000.0, "ml a litros" to 0.001, "minutos a horas" to 0.0166667, "días a horas" to 24.0, "semanas a días" to 7.0, "mb a gb" to 0.0009765625, "tb a gb" to 1024.0, "nudos a kmh" to 1.852, "kmh a mph" to 0.621371, "mph a kmh" to 1.60934, "hectáreas a m2" to 10000.0, 
    "km a millas" to 0.621371, "millas a km" to 1.60934, "kg a libras" to 2.20462, "libras a kg" to 0.453592,
    "cm a pulgadas" to 0.393701, "pulgadas a cm" to 2.54, "metros a pies" to 3.28084, "pies a metros" to 0.3048,
    "litros a galones" to 0.264172, "galones a litros" to 3.78541, "gramos a onzas" to 0.035274, "onzas a gramos" to 28.3495,
    "horas a minutos" to 60.0, "minutos a segundos" to 60.0, "gb a mb" to 1024.0)

private fun round(v: Double) = (Math.round(v * 100) / 100.0).toString()

fun Activity.command(text: String): String? {
    val t = text.lowercase().trim().trim('¿', '?', '!', '.')
    val audio = getSystemService(AudioManager::class.java)
    fun volume(direction: Int) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    fun media(code: Int) { audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }
    fun battery() = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    if (t.startsWith("calcula ")) return calculate(t.drop(8))?.let { "Son " + round(it) + ", señor." } ?: "No pude calcularlo."
    Regex("([\\d.]+) ?(?:%|por ciento) de ([\\d.]+)").matchEntire(t)?.let { m ->
        val a = m.groupValues[1].toDoubleOrNull(); val b = m.groupValues[2].toDoubleOrNull()
        if (a != null && b != null) return round(a * b / 100)
    }
    Regex("convierte ([\\d.]+) (.+)").matchEntire(t)?.let { m ->
        val v = m.groupValues[1].toDoubleOrNull(); val f = units[m.groupValues[2]]
        if (v != null && f != null) return round(v * f) + " " + m.groupValues[2].substringAfter(" a ")
    }
    Regex("cu[aá]ntos d[ií]as faltan para (\\d{4}-\\d{2}-\\d{2})").matchEntire(t)?.let { m ->
        return try { "Faltan " + (LocalDate.parse(m.groupValues[1]).toEpochDay() - LocalDate.now().toEpochDay()) + " días." } catch (e: Exception) { "Esa fecha no es válida." }
    }
    if (t.startsWith("abre ")) {
        val name = t.drop(5)
        val app = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .firstOrNull { it.loadLabel(packageManager).toString().equals(name, true) }
        val open = app?.let { packageManager.getLaunchIntentForPackage(it.activityInfo.packageName) }
        if (open != null) { startActivity(open); return "Abriendo $name." }
        val own = when (name) { "stark visión", "stark vision", "el escáner" -> VisionActivity::class.java; "el taller", "taller 3d" -> StudioActivity::class.java; else -> null }
        if (own != null) { startActivity(Intent(this, own)); return "Enseguida, señor." }
        return "No encuentro $name."
    }
    if (t.startsWith("busca en mis notas ")) {
        val q = t.drop(19)
        val prefs = getSharedPreferences("franco", 0)
        val found = listOf("memory", "projects", "scans", "history").flatMap { prefs.getString(it, "").orEmpty().split("\\n", "\n", "},{") }.filter { it.contains(q, true) }.take(5)
        return if (found.isEmpty()) "No encontré nada sobre $q." else found.joinToString("\n") { it.take(200) }
    }
    if (t.startsWith("construye ") || t.startsWith("crea mecanismo ")) {
            val intent = Intent(this, ConstructorActivity::class.java).putExtra("pedido", t.substringAfter(" "))
            startActivity(intent); return "Iniciando ensamblaje de: ${t.substringAfter(" ")}."
        }
        return when (t) {
        "sube el volumen", "sube volumen" -> { volume(AudioManager.ADJUST_RAISE); "Hecho." }
        "baja el volumen", "baja volumen" -> { volume(AudioManager.ADJUST_LOWER); "Hecho." }
        "silencia" -> { volume(AudioManager.ADJUST_MUTE); "En silencio." }
        "activa el sonido" -> { volume(AudioManager.ADJUST_UNMUTE); "Sonido activado." }
        "pausa", "pausa la música", "reproduce", "pon música" -> { media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); "Hecho." }
        "siguiente canción" -> { media(KeyEvent.KEYCODE_MEDIA_NEXT); "Siguiente." }
        "canción anterior" -> { media(KeyEvent.KEYCODE_MEDIA_PREVIOUS); "Volviendo." }
        "batería" -> "Queda un " + battery() + " por ciento."
        "qué día es" -> "Hoy es " + LocalDate.now()
        "mis alarmas" -> { startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)); "Aquí están." }
        "buenos días", "buenas tardes", "buenas noches", "estado", "informe" -> {
            val hour = LocalTime.now().hour
            val hello = if (hour < 12) "Buenos días" else if (hour < 20) "Buenas tardes" else "Buenas noches"
            "$hello, señor. Son las " + LocalTime.now().toString().take(5) + " y la batería está al " + battery() + " por ciento."
        }
        else -> null
    }
}
