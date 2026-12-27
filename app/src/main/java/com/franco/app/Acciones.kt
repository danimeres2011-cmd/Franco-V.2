package com.franco.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.widget.*

private class Contact(val name: String, val number: String, val photo: String?)

// Devuelve true si la orden era un mensaje o una llamada. Nada sale sin confirmar.
fun Activity.contactAction(order: String, info: (String) -> Unit): Boolean {
    val clean = order.trim().trimEnd('.').replace(Regex("^franco[, ]+", RegexOption.IGNORE_CASE), "")
    val msg = Regex("(?:env[ií]a|manda)(?:le)? un mensaje a (.+?)(?:(?: diciendo(?: que)?| que diga|:) (.+))?", RegexOption.IGNORE_CASE).matchEntire(clean)
    val call = Regex("llama a (.+)", RegexOption.IGNORE_CASE).matchEntire(clean)
    val who = (msg ?: call)?.groupValues?.get(1)?.trim() ?: return false
    val needed = arrayOf(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.CALL_PHONE)
    if (needed.any { checkSelfPermission(it) != 0 }) { requestPermissions(needed, 9); info("Faltan permisos. Autorízalos y vuelve a intentarlo."); return true }
    val found = mutableListOf<Contact>()
    contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NORMALIZED_NUMBER, Phone.PHOTO_URI),
        Phone.DISPLAY_NAME + " LIKE ?", arrayOf("%$who%"), null)?.use {
        while (it.moveToNext()) it.getString(1)?.let { n -> found.add(Contact(it.getString(0), n, it.getString(2))) }
    }
    val list = found.distinctBy { it.number }
    fun confirm(c: Contact) {
        val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(48, 24, 48, 0)
        val image = ImageView(this)
        if (c.photo != null) image.setImageURI(Uri.parse(c.photo)) else image.setImageResource(android.R.drawable.sym_def_app_icon)
        box.addView(image, LinearLayout.LayoutParams(-1, 420))
        val text = EditText(this); text.setText(msg?.groupValues?.get(2).orEmpty()); text.hint = "Escriba el mensaje"
        if (msg != null) box.addView(text)
        AlertDialog.Builder(this).setTitle("¿Es ${c.name}? ${c.number}").setView(box).setNegativeButton("No", null)
            .setPositiveButton(if (msg != null) "Sí, enviar" else "Sí, llamar") { _, _ ->
                try {
                    if (msg == null) startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", c.number, null)))
                    else if (text.text.isNotBlank()) {
                        FrancoService.message = text.text.toString(); FrancoService.until = System.currentTimeMillis() + 8000
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + c.number.filter { it.isDigit() } + "?text=" + Uri.encode(text.text.toString()))).setPackage("com.whatsapp"))
                    } else info("Falta el contenido del mensaje.")
                } catch (e: Exception) { FrancoService.message = null; info("No pude hacerlo: ${e.message}") }
            }.show()
    }
    when (list.size) {
        0 -> info("No encontré el contacto $who.")
        1 -> confirm(list[0])
        else -> AlertDialog.Builder(this).setTitle("¿A quién te refieres?").setItems(list.map { it.name + " " + it.number }.toTypedArray()) { _, i -> confirm(list[i]) }.show()
    }
    return true
}
