package com.franco.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Bundle
import android.speech.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.widget.*

class FrancoService : AccessibilityService() {
    companion object { @Volatile var message: String? = null; var until = 0L }

    private var panel: LinearLayout? = null
    private lateinit var status: TextView
    private lateinit var yes: Button
    private lateinit var no: Button
    private var pending: (() -> Boolean)? = null
    private var speech: SpeechRecognizer? = null

    override fun onServiceConnected() {
        status = TextView(this).apply { text = "Franco listo" }
        fun button(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
        yes = button("Autorizar") { val a = pending; cancel(); status.text = if (a?.invoke() == true) "Hecho" else "La pantalla cambió; no hice nada" }
        no = button("Cancelar") { cancel(); status.text = "Cancelado" }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(0xEE000000.toInt()); setPadding(16, 16, 16, 16)
            addView(status); addView(button("Hablar") { listen() }); addView(yes); addView(no)
            addView(button("APAGAR") { disableSelf() })
        }
        cancel()
        getSystemService(WindowManager::class.java).addView(box, WindowManager.LayoutParams(
            520, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL })
        panel = box
    }

    private fun cancel() { pending = null; yes.visibility = View.GONE; no.visibility = View.GONE }

    private fun ask(question: String, action: () -> Boolean) {
        pending = action; status.text = question
        yes.visibility = View.VISIBLE; no.visibility = View.VISIBLE
    }

    private fun all(n: Node?): List<Node> =
        if (n == null) emptyList() else listOf(n) + (0 until n.childCount).flatMap { all(n.getChild(it)) }

    private fun label(n: Node) = (n.text ?: n.contentDescription)?.toString().orEmpty()

    private fun run(order: String) {
        cancel()
        val cmd = order.trim()
        val arg = cmd.substringAfter(' ', "")
        when (cmd.substringBefore(' ').lowercase()) {
            "atrás" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "inicio" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "baja", "sube" -> {
                val action = if (cmd.startsWith("baja", true)) Node.ACTION_SCROLL_FORWARD else Node.ACTION_SCROLL_BACKWARD
                all(rootInActiveWindow).firstOrNull { it.isScrollable }?.performAction(action)
            }
            "abre" -> {
                val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                val app = apps.firstOrNull { it.loadLabel(packageManager).toString().equals(arg, true) }
                val intent = app?.let { packageManager.getLaunchIntentForPackage(it.activityInfo.packageName) }
                if (intent == null) status.text = "No encuentro $arg" else startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "pulsa" -> {
                val found = all(rootInActiveWindow).filter { label(it).equals(arg, true) }
                val node = found.singleOrNull()
                if (node == null) { status.text = "Hay ${found.size} coincidencias; no pulso"; return }
                val seen = label(node)
                ask("¿Pulsar «$seen»?") {
                    var target: Node? = node
                    while (target != null && !target.isClickable) target = target.parent
                    node.refresh() && label(node) == seen && target?.performAction(Node.ACTION_CLICK) == true
                }
            }
            "escribe" -> {
                val field = rootInActiveWindow?.findFocus(Node.FOCUS_INPUT)
                if (field == null || field.isPassword) { status.text = "Toca antes un campo que no sea de contraseña"; return }
                ask("¿Escribir «$arg»? Sustituye lo que haya.") {
                    field.refresh() && field.isFocused && field.performAction(Node.ACTION_SET_TEXT,
                        Bundle().apply { putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, arg) })
                }
            }
            else -> status.text = "Comando no reconocido. Prueba con: atrás, inicio, baja, sube, abre, pulsa o escribe."
        }
    }

    private fun listen() {
        cancel(); speech?.destroy()
        speech = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle) {
                    b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { status.text = it; run(it) }
                }
                override fun onError(e: Int) { status.text = "No te oí (error $e)" }
                override fun onReadyForSpeech(b: Bundle?) { status.text = "Escuchando…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(b: Bundle?) {}
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        val m = message ?: return
        if (System.currentTimeMillis() > until) { message = null; return }
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != "com.whatsapp") return
        val nodes = all(root)
        if (nodes.none { it.isEditable && it.text?.toString() == m }) return
        val button = nodes.singleOrNull { it.isClickable && label(it).equals("Enviar", true) } ?: return
        message = null
        button.performAction(Node.ACTION_CLICK)
    }
    override fun onInterrupt() {}
    override fun onDestroy() {
        speech?.destroy()
        panel?.let { getSystemService(WindowManager::class.java).removeView(it) }
        super.onDestroy()
    }
}
