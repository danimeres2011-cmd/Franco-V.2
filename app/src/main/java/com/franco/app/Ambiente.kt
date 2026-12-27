package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.TextView

/** Animaciones de entrada en todas las pantallas y engranaje de configuración. */
object Ambiente : Application.ActivityLifecycleCallbacks {
    override fun onActivityPostCreated(a: Activity, b: Bundle?) {
        val raiz = a.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (a.getSharedPreferences("franco", 0).getBoolean("stark_anim", true)) raiz.getChildAt(0)?.apply {
            alpha = 0f; scaleX = 1.08f; scaleY = 1.08f
            animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(OvershootInterpolator(1.2f)).start()
        }
        if (a !is MainActivity && a !is StarkHubActivity) return
        val d = a.resources.displayMetrics.density
        val engranaje = TextView(a).apply {
            text = "⚙"; textSize = 26f; setTextColor(Tema.AZUL); gravity = Gravity.CENTER
            contentDescription = "Configuración"
            setOnClickListener {
                animate().rotationBy(180f).setDuration(250).withEndAction {
                    if (a is StarkHubActivity) a.configurar() else if (a is MainActivity) ajustes(a)
                }.start()
            }
        }
        val margen = a.windowManager.currentWindowMetrics.windowInsets.getInsets(android.view.WindowInsets.Type.statusBars()).top
        a.addContentView(engranaje, FrameLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt(), Gravity.TOP or Gravity.END).apply { topMargin = margen })
    }

    private fun ajustes(a: MainActivity) {
        AlertDialog.Builder(a).setTitle("Configuración")
            .setItems(arrayOf("Clave de IA", "Activar o desactivar «Oye Franco»", "Permitir «Oye Franco» sobre otras apps", "Permisos de Franco", "Activar o desactivar modo guía (paso a paso)")) { _, i ->
                val paquete = Uri.parse("package:" + a.packageName)
                when (i) {
                    4 -> a.getSharedPreferences("franco", 0).let { p ->
                        val activo = !p.getBoolean("guia", false); p.edit().putBoolean("guia", activo).apply()
                        android.widget.Toast.makeText(a, if (activo) "Modo guía activado" else "Modo normal", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    0 -> a.askKey()
                    1 -> a.alternarOye()
                    2 -> a.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, paquete))
                    3 -> a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paquete))
                }
            }.show()
    }

    override fun onActivityCreated(a: Activity, b: Bundle?) {}
    override fun onActivityStarted(a: Activity) {}
    override fun onActivityResumed(a: Activity) {}
    override fun onActivityPaused(a: Activity) {}
    override fun onActivityStopped(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
    override fun onActivityDestroyed(a: Activity) {}
}
