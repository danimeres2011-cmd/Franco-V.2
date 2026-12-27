package com.franco.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private fun llave(): SecretKey {
    val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (almacen.getKey("franco_claves", null) as? SecretKey)?.let { return it }
    val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generador.init(KeyGenParameterSpec.Builder("franco_claves", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    return generador.generateKey()
}

fun Context.guardarClave(valor: String) {
    val cifrador = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, llave()) }
    val datos = cifrador.iv + cifrador.doFinal(valor.toByteArray())
    getSharedPreferences("franco", 0).edit().putString("key_cifrada", Base64.encodeToString(datos, Base64.NO_WRAP)).remove("key").apply()
}

fun Context.claveIA(): String {
    val prefs = getSharedPreferences("franco", 0)
    // La clave antigua sin cifrar se convierte la primera vez
    prefs.getString("key", null)?.let { antigua -> runCatching { guardarClave(antigua) }; return antigua }
    val guardada = prefs.getString("key_cifrada", null) ?: return ""
    return runCatching {
        val datos = Base64.decode(guardada, Base64.NO_WRAP)
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, datos, 0, 12)) }
        String(cifrador.doFinal(datos, 12, datos.size - 12))
    }.getOrDefault("")
}

