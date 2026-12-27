package com.franco.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Choreographer
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import com.google.android.filament.IndirectLight
import com.google.android.filament.Skybox
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Visor de modelos GLB con materiales y texturas reales (motor Filament). */
class GlbActivity : Activity() {
    companion object { init { Utils.init() } }

    private lateinit var viewer: ModelViewer
    private var isDestroyedViewer = false
    private val frames = object : Choreographer.FrameCallback {
        override fun doFrame(time: Long) {
            Choreographer.getInstance().postFrameCallback(this)
            viewer.render(time)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val surface = SurfaceView(this)
        viewer = ModelViewer(surface)
        surface.setOnTouchListener(viewer)
        isDestroyedViewer = false
        viewer.scene.skybox = Skybox.Builder().color(0.05f, 0.07f, 0.11f, 1f).build(viewer.engine)
        viewer.scene.indirectLight = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(1f, 1f, 1f)).intensity(30000f).build(viewer.engine)
        val sun = com.google.android.filament.EntityManager.get().create()
        com.google.android.filament.LightManager.Builder(com.google.android.filament.LightManager.Type.DIRECTIONAL)
            .color(1f, 0.95f, 0.9f).intensity(60000f).direction(-0.5f, -0.6f, -0.6f).build(viewer.engine, sun)
        viewer.scene.addEntity(sun)
        val open = Button(this)
        open.text = "Abrir modelo GLB"
        open.setTextColor(Color.CYAN)
        open.setOnClickListener {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1)
        }
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.BLACK)
        root.addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
        val included = Button(this)
        included.text = "Modelos incluidos"
        included.setTextColor(Color.CYAN)
        included.setOnClickListener {
            val names = assets.list("modelos").orEmpty()
            android.app.AlertDialog.Builder(this).setTitle(if (names.isEmpty()) "No se incluyeron modelos" else "Modelos incluidos")
                .setItems(names.map { it.removeSuffix(".glb") }.toTypedArray()) { _, i ->
                    val bytes = assets.open("modelos/" + names[i]).use { it.readBytes() }
                    if (show(bytes)) File(filesDir, "ultimo.glb").writeBytes(bytes)
                }.show()
        }
        root.addView(included)
        root.addView(open)
        val saved = Button(this)
        saved.text = "Modelos guardados"
        saved.setTextColor(Color.CYAN)
        saved.setOnClickListener { mostrarGuardados() }
        val biblio = Button(this)
        biblio.text = "Moléculas guardadas"
        biblio.setTextColor(Color.CYAN)
        biblio.setOnClickListener { mostrarMoleculasBiblioteca() }
        root.addView(saved)
        val ask = Button(this)
        ask.text = "Pedir un modelo a la IA"
        ask.setTextColor(Color.CYAN)
        ask.setOnClickListener { askModel() }
        root.addView(ask)
        setContentView(root)
        val last = File(filesDir, "ultimo.glb")
        if (last.exists()) show(last.readBytes())
    }

    private fun mostrarMoleculasBiblioteca() {
        val todas = MolecularActivity.bibliotecaGuardada(this)
        val keys = todas.keys().asSequence().toList()
        if (keys.isEmpty()) { Toast.makeText(this, "Biblioteca vacía", Toast.LENGTH_SHORT).show(); return }
        android.app.AlertDialog.Builder(this).setTitle("Mis Moléculas").setItems(keys.toTypedArray()) { _, i ->
            val datos = todas.getString(keys[i])
            startActivity(android.content.Intent(this, MolecularActivity::class.java).putExtra("cargar", datos))
        }.show()
    }

    private fun mostrarGuardados() {
        val files = filesDir.listFiles { _, name -> name.endsWith(".glb") && name != "ultimo.glb" }.orEmpty()
        if (files.isEmpty()) {
            Toast.makeText(this, "No hay modelos guardados", Toast.LENGTH_SHORT).show()
            return
        }
        val names = files.map { it.nameWithoutExtension }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Mis Modelos").setItems(names) { _, i ->
            show(files[i].readBytes())
            File(filesDir, "ultimo.glb").writeBytes(files[i].readBytes())
        }.show()
    }

    private fun guardarModelo(nombre: String, bytes: ByteArray) {
        File(filesDir, "$nombre.glb").writeBytes(bytes)
        Toast.makeText(this, "Guardado como $nombre", Toast.LENGTH_SHORT).show()
    }

    private fun askModel() {
        val field = android.widget.EditText(this)
        field.hint = "Ej.: un sofá elegante"
        android.app.AlertDialog.Builder(this).setTitle("¿Qué quiere ver?").setView(field).setPositiveButton("Buscar") { _, _ ->
            val wish = field.text.toString()
            val names = assets.list("modelos").orEmpty()
            val key = claveIA()
            if (wish.isBlank()) return@setPositiveButton
            if (key.isEmpty()) {
                Toast.makeText(this, "Ponga antes su clave IA.", Toast.LENGTH_LONG).show()
                return@setPositiveButton
            }
            Toast.makeText(this, "Buscando…", Toast.LENGTH_SHORT).show()
            Thread {
                val answer = runCatching {
                    askAI(key, "Petición: $wish. Modelos 3D disponibles (nombres en inglés): ${names.joinToString()}. " +
                        "Responde solo con el nombre exacto del que represente ese objeto, o NINGUNO.")
                }
                runOnUiThread {
                    val text = answer.getOrNull()
                    val found = names.firstOrNull { text?.contains(it.removeSuffix(".glb"), true) == true }
                    if (isFinishing) return@runOnUiThread
                    if (text == null) {
                        Toast.makeText(this, "La IA no respondió.", Toast.LENGTH_LONG).show()
                    } else if (found != null) {
                        show(assets.open("modelos/$found").use { it.readBytes() })
                    } else {
                        Toast.makeText(this, "No lo tengo; lo construyo por piezas.", Toast.LENGTH_LONG).show()
                        startActivity(Intent(this, ConstructorActivity::class.java).putExtra("pedido", wish))
                    }
                }
            }.start()
        }.show()
    }

    private fun show(bytes: ByteArray): Boolean {
        if (bytes.size < 12 || String(bytes, 0, 4) != "glTF") {
            Toast.makeText(this, "Ese archivo no es un GLB válido.", Toast.LENGTH_LONG).show()
            return false
        }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.flip()
        viewer.loadModelGlb(buffer)
        viewer.transformToUnitCube()
        return true
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (result != RESULT_OK) return
        try {
            val bytes = contentResolver.openInputStream(uri)!!.use { it.readNBytes(60_000_001) }
            if (bytes.size > 60_000_000) {
                Toast.makeText(this, "El modelo supera 60 MB.", Toast.LENGTH_LONG).show()
            } else if (show(bytes)) {
                File(filesDir, "ultimo.glb").writeBytes(bytes)
                val field = android.widget.EditText(this)
                android.app.AlertDialog.Builder(this).setTitle("Guardar modelo").setMessage("Nombre:").setView(field)
                    .setPositiveButton("Guardar") { _, _ ->
                        val n = field.text.toString().trim()
                        if (n.isNotEmpty()) guardarModelo(n, bytes)
                    }.setNegativeButton("No", null).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "No pude abrirlo: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        Choreographer.getInstance().postFrameCallback(frames)
    }

    override fun onPause() {
        super.onPause()
        Choreographer.getInstance().removeFrameCallback(frames)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!isDestroyedViewer) {
            viewer.engine.destroy()
            isDestroyedViewer = true
        }
    }
}
