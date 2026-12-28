import java.net.URI
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.franco.app"
    compileSdk = 35
    defaultConfig { applicationId = "com.franco.app"; minSdk = 35; targetSdk = 35; versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt()?.plus(2000) ?: 93; versionName = "92.1"
    manifestPlaceholders["commit"] = System.getenv("GITHUB_SHA")?.take(7) ?: "local" }
    val firmaRuta = System.getenv("FIRMA_KEYSTORE")
    if (!firmaRuta.isNullOrEmpty()) {
        val fija = signingConfigs.create("fija") {
            storeFile = file(firmaRuta)
            storePassword = System.getenv("FIRMA_PASSWORD")
            keyAlias = "franco"
            keyPassword = System.getenv("FIRMA_PASSWORD")
        }
        buildTypes { getByName("debug") { signingConfig = fija } }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    val filament = "1.56.0"
    implementation("com.google.android.filament:filament-android:$filament")
    implementation("com.google.android.filament:gltfio-android:$filament")
    implementation("com.google.android.filament:filament-utils-android:$filament")
    val cam = "1.4.1"
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.camera:camera-camera2:$cam")
    implementation("androidx.camera:camera-lifecycle:$cam")
    implementation("androidx.camera:camera-view:$cam")
    implementation("androidx.camera:camera-mlkit-vision:$cam")
    implementation("com.google.mlkit:object-detection:17.0.2")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
}

// Descarga los modelos al compilar para incluirlos en la app. Si falla uno, la compilación sigue.
tasks.register("descargarModelos") {
    doLast {
        val dir = file("src/main/assets/modelos")
        dir.mkdirs()
        for (m in listOf("WaterBottle", "Avocado", "BoomBox", "Lantern", "BarramundiFish", "Corset",
            "ToyCar", "SheenChair", "GlamVelvetSofa", "ChairDamaskPurplegold", "IridescenceLamp",
            "MaterialsVariantsShoe", "AntiqueCamera", "Duck", "Fox", "CesiumMilkTruck")) {
            val out = dir.resolve("$m.glb")
            if (out.exists()) continue
            try {
                val c = URI("https://raw.githubusercontent.com/KhronosGroup/glTF-Sample-Assets/main/Models/$m/glTF-Binary/$m.glb").toURL().openConnection()
                c.connectTimeout = 20000
                c.readTimeout = 60000
                out.writeBytes(c.getInputStream().use { it.readBytes() })
            } catch (e: Exception) {
                logger.warn("No se pudo descargar $m: ${e.message}")
            }
        }
    }
}
tasks.configureEach { if (name == "preBuild") dependsOn("descargarModelos") }
