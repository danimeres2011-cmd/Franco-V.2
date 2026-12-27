package com.franco.app

import android.app.Activity
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView

// Paleta y formas de la HUD: negro, azul eléctrico y líneas finas.
object Tema {
    val FONDO = Color.rgb(12, 8, 8)
    val PANEL = Color.rgb(32, 14, 14)
    val AZUL = Color.rgb(255, 190, 60)
    val TENUE = Color.rgb(200, 160, 145)
    val LINEA = Color.argb(170, 220, 55, 45)
    fun panel(radio: Float = 24f, relleno: Int = PANEL, borde: Int = LINEA): Drawable = Corte(radio * 0.7f, relleno, borde)
}

class Corte(private val corte: Float, private val relleno: Int, private val borde: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val l = bounds.left + 2f; val t = bounds.top + 2f; val r = bounds.right - 2f; val b = bounds.bottom - 2f
        val k = minOf(corte, (b - t) / 2)
        val forma = Path().apply { moveTo(l + k, t); lineTo(r, t); lineTo(r, b - k); lineTo(r - k, b); lineTo(l, b); lineTo(l, t + k); close() }
        p.style = Paint.Style.FILL; p.color = relleno; c.drawPath(forma, p)
        if (Color.alpha(borde) == 0) return
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = borde; c.drawPath(forma, p)
        p.strokeWidth = 5f; p.color = Tema.AZUL
        c.drawLine(l, t + k, l + k, t, p); c.drawLine(r - k, b, r, b - k, p)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

class Fondo : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat(); val h = bounds.height().toFloat()
        c.drawColor(Tema.FONDO)
        p.shader = RadialGradient(w / 2, h * 0.16f, w * 0.9f, Color.argb(70, 20, 120, 200), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null; p.color = Color.argb(15, 48, 205, 255); p.strokeWidth = 1f
        var x = 0f
        while (x < w) { c.drawLine(x, 0f, x, h, p); x += 72f }
        var y = 0f
        while (y < h) { c.drawLine(0f, y, w, y, p); y += 72f }
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
}

fun Activity.futurize() {
    fun walk(v: View) {
        if (v is Button && v.tag != "tab") {
            v.isAllCaps = false
            v.stateListAnimator = null
            v.setTextColor(Color.WHITE)
            v.background = Tema.panel()
            v.setOnTouchListener { view, e ->
                val down = e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE
                if (e.action == MotionEvent.ACTION_DOWN) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                view.animate().alpha(if (down) 0.55f else 1f).setDuration(90).start()
                false
            }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
    }
    walk(findViewById(android.R.id.content))
}

fun Activity.boot(title: String) {
    val cover = TextView(this)
    cover.text = title
    cover.textSize = 22f
    cover.letterSpacing = 0.3f
    cover.gravity = Gravity.CENTER
    cover.setTextColor(Color.CYAN)
    cover.setShadowLayer(12f, 0f, 0f, Color.CYAN)
    cover.setBackgroundColor(Tema.FONDO)
    findViewById<ViewGroup>(android.R.id.content).addView(cover)
    cover.animate().alpha(0f).setStartDelay(400).setDuration(300)
        .withEndAction { (cover.parent as? ViewGroup)?.removeView(cover) }.start()
}
