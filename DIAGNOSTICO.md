## Diagnóstico de Implementación Gemini

- **Ruta del archivo:** `app/src/main/java/com/franco/app/AnalisisIA.kt` (Chat) y `app/src/main/java/com/franco/app/Constructor.kt` (Constructor).
- **Cliente:** Se utiliza una función `askAI` (invocada desde `AnalisisIA.kt` y `Constructor.kt`). Según el análisis, no se usa el SDK oficial de Android (`com.google.ai.client.generativeai`), sino una implementación externa (probablemente REST/Retrofit envuelta en esa función).
- **Versión del SDK:** N/A (no se detecta el SDK oficial en `build.gradle.kts`).
- **Ubicación de systemInstruction:** 
    - **Chat:** En `AnalisisIA.kt`, línea 64: `askAI(clave, "Responde en español y distingue lo que ves de lo que estimas. $orden", photo = jpg)`.
    - **Constructor:** En `Constructor.kt`, línea 170: `askAI(clave, "Eres ingeniero. Petición: $pedido...", json = true)`.