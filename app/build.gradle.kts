plugins { id("com.android.application") }

android {
    namespace = "com.hernyt22.watcht22"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.hernyt22.watcht22"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    implementation(project(":protocol"))
    // Conversor de imagenes de Bluetrum (ver app/libs, fuera de git).
    implementation(fileTree("libs") { include("*.aar") })
    // Lector de QR de Google: no pide permiso de camara.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
}
