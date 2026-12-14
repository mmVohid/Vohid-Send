import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins { kotlin("jvm"); kotlin("plugin.compose"); id("org.jetbrains.compose") }
kotlin { jvmToolchain(17) }
sourceSets["main"].kotlin.srcDir("../shared-ui")

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("com.google.zxing:core:3.5.3")
}

compose.desktop.application {
    mainClass = "uz.vohid.send.desktop.MainKt"
    nativeDistributions {
        targetFormats(TargetFormat.Msi)
        packageName = "VohidSend"
        packageVersion = "1.0.0"
        modules("java.naming")
        windows { menu = true; shortcut = true; perUserInstall = true }
    }
}
