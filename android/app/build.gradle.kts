import java.net.URI

plugins {
    id("com.android.application")
}

val sherpaVersion = "2.0.3"
val sherpaAarFile = file("libs/sherpa-onnx-$sherpaVersion.aar")
val sherpaAarUrl =
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaVersion/sherpa-onnx-static-link-onnxruntime-$sherpaVersion.aar"

val ensureSherpaOnnxAar = tasks.register("ensureSherpaOnnxAar") {
    outputs.file(sherpaAarFile)
    doLast {
        if (!sherpaAarFile.exists()) {
            sherpaAarFile.parentFile.mkdirs()
            logger.lifecycle("Downloading sherpa-onnx AAR ($sherpaVersion)...")
            URI(sherpaAarUrl).toURL().openStream().use { input ->
                sherpaAarFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn(ensureSherpaOnnxAar)
}

android {
    namespace = "com.dhwanilekh.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dhwanilekh.app"
        minSdk = 26
        targetSdk = 35
        versionCode = (project.findProperty("versionCode")?.toString()?.toIntOrNull()) ?: 5
        versionName = (project.findProperty("versionName")?.toString()) ?: "0.3.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign release builds with debug key when no release keystore is configured
            // so anyone can install the APK directly on Android devices.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(files("libs/sherpa-onnx-$sherpaVersion.aar"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.apache.commons:commons-compress:1.27.1")

    testImplementation("junit:junit:4.13.2")
}
