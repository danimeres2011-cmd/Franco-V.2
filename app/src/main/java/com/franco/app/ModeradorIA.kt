package com.franco.app

object ModeradorIA {
    private val reglasProhibidas = listOf("violencia", "ilegal", "sexo", "malicioso")
    
    fun aplicar(input: String): String {
        val esSeguro = reglasProhibidas.none { input.contains(it, true) }
        return if (esSeguro) "Actúa como un ingeniero experto. $input" 
               else "Análisis denegado: violación de políticas configuradas en Franco central."
    }
}
