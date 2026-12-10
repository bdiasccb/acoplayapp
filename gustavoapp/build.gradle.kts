import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Ícone do app (foto do Gustavo) guardado em texto base64
val icone = file("src/main/res/mipmap-xxxhdpi/ic_launcher.webp")
if (!icone.exists()) {
    icone.parentFile.mkdirs()
    icone.writeBytes(Base64.getMimeDecoder().decode(file("icone.webp.b64").readText()))
}

android {
    namespace = "com.acoplay.gustavo"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.acoplay.gustavo"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    signingConfigs {
        getByName("debug") {
            val ks = file("$rootDir/keystore/aco.keystore")
            if (!ks.exists()) {
                ks.parentFile.mkdirs()
                ks.writeBytes(Base64.getMimeDecoder().decode(file("$rootDir/keystore/aco.keystore.b64").readText()))
            }
            storeFile = ks
            storePassword = "acoplay123"
            keyAlias = "aco"
            keyPassword = "acoplay123"
        }
    }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.2")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
}
