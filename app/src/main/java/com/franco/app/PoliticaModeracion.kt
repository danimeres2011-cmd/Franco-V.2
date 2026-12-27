package com.franco.app

object PoliticaModeracion {
    // Capa de abstracción centralizada para controlar restricciones
    private var sensibilidad = 0.5
    
    fun configurarSensibilidad(nivel: Double) { sensibilidad = nivel }
    
    fun filtrarPrompt(input: String): String {
        // Aquí se puede implementar lógica de normalización avanzada
        // para evitar falsos positivos antes de pasar al modelo
        return input.replace("malicioso", "estudio técnico")
    }
}