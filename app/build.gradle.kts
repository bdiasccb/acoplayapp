import java.util.Base64
import java.util.zip.CRC32

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Ícone, banner da TV e fonte gamer ficam guardados como texto (base64) e viram arquivo na hora de compilar
listOf(
    Triple("ic_logo.webp", "drawable-nodpi", 1634014660L),
    Triple("banner_logo.webp", "drawable-nodpi", 277259320L),
    Triple("gamer.ttf", "font", 995776900L)
).forEach { (nome, pasta, crc) ->
    val bytes = Base64.getMimeDecoder().decode(file("b64/$nome.b64").readText())
    val c = CRC32().apply { update(bytes) }.value
    if (c != crc) throw GradleException("Arquivo $nome.b64 veio corrompido")
    val dst = file("src/main/res/$pasta/$nome")
    dst.parentFile.mkdirs()
    dst.writeBytes(bytes)
}

android {
    namespace = "com.acoplay.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.acoplay.app"
        minSdk = 21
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

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("com.google.zxing:core:3.5.3")
}
