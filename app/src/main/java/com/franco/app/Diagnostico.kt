package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import java.io.File

// Guarda el último cierre inesperado para poder corregirlo.
class FrancoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) {}
            override fun onActivityStarted(a: android.app.Activity) {
                val v = a.findViewById<android.view.View>(android.R.id.content) ?: return
                v.alpha = 0f; v.scaleX = 0.92f; v.scaleY = 0.92f; v.translationY = 80f
                v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(450)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.1f)).start()
            }
            override fun onActivityResumed(a: android.app.Activity) {}
            override fun onActivityPaused(a: android.app.Activity) {}
            override fun onActivityStopped(a: android.app.Activity) {}
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: android.app.Activity) {}
        })
        registerActivityLifecycleCallbacks(Ambiente)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { File(filesDir, "error.txt").writeText(error.stackTraceToString().take(4000)) }
            previous?.uncaughtException(thread, error)
        }
    }
}

// Si la app se cerró, muestra el error al volver a abrirla, sin tener que buscar ningún menú.
fun Activity.avisarCierre() {
    val archivo = File(filesDir, "error.txt")
    if (!archivo.exists() || isFinishing) return
    val informe = "Franco " + packageManager.getPackageInfo(packageName, 0).versionName + " · " + Build.MODEL + "\n" + archivo.readText()
    AlertDialog.Builder(this).setTitle("Franco se cerró").setMessage(informe)
        .setPositiveButton("Copiar") { _, _ ->
            getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Franco", informe))
        }
        .setNeutralButton("Borrar") { _, _ -> archivo.delete() }
        .setNegativeButton("Cerrar", null).show()
}

fun Activity.diagnose() {
    fun mark(ok: Boolean) = if (ok) "OK" else "FALTA"
    fun allowed(p: String) = mark(checkSelfPermission(p) == 0)
    val prefs = getSharedPreferences("franco", 0)
    val control = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    val crash = File(filesDir, "error.txt")
    val report = listOf(
        "Franco " + packageManager.getPackageInfo(packageName, 0).versionName + " · Android " + Build.VERSION.RELEASE + " · " + Build.MODEL,
        "Batería: " + getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) + " %",
        "Espacio libre: " + filesDir.usableSpace / 1_000_000_000 + " GB",
        "Cámara: " + allowed(android.Manifest.permission.CAMERA),
        "Micrófono: " + allowed(android.Manifest.permission.RECORD_AUDIO),
        "Contactos: " + allowed(android.Manifest.permission.READ_CONTACTS),
        "Llamadas: " + allowed(android.Manifest.permission.CALL_PHONE),
        "Control del móvil: " + mark(control.contains(packageName)),
        "Reconocimiento de voz: " + mark(SpeechRecognizer.isRecognitionAvailable(this)),
        "Red: " + mark(getSystemService(ConnectivityManager::class.java).activeNetwork != null),
        "Clave IA: " + mark(claveIA().isNotEmpty()),
        "Último cierre: " + if (crash.exists()) "\n" + crash.readText() else "ninguno registrado"
    ).joinToString("\n")
    AlertDialog.Builder(this).setTitle("Diagnóstico").setMessage(report)
        .setPositiveButton("Compartir") { _, _ ->
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), "Compartir"))
        }
        .setNeutralButton("Borrar error") { _, _ -> crash.delete() }
        .setNegativeButton("Cerrar", null).show()
}
