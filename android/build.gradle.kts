plugins { id("com.android.application"); kotlin("android"); kotlin("plugin.compose") }

android {
    namespace = "uz.vohid.send.android"
    compileSdk = 35
    defaultConfig {
        applicationId = "uz.vohid.send"
        minSdk = 29
        targetSdk = 35
        versionCode = 34
        versionName = "1.28.0"
    }
    // Release ham o'sha doimiy kalit bilan imzolanadi: eski ilova ustiga o'rnatiladi
    buildTypes {
        release { signingConfig = signingConfigs.getByName("debug") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

    // Doimiy imzo: kalit GitHub secrets'dan keladi, repoda saqlanmaydi
    val keystore = System.getenv("SIGNING_KEYSTORE")
    if (!keystore.isNullOrEmpty()) {
        signingConfigs.getByName("debug") {
            storeFile = file(keystore)
            storePassword = System.getenv("SIGNING_PASSWORD")
            keyAlias = "vohid"
            keyPassword = System.getenv("SIGNING_PASSWORD")
        }
    }
}
kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("com.google.zxing:core:3.5.3")
}
