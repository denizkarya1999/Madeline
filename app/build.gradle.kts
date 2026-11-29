import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing is read from keystore.properties in the project root. That file and the
// keystore it points to are never committed (see keystore.properties.example).
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystoreProperties.getProperty("storeFile") != null

android {
    namespace = "com.developer27.madeline"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.developer27.madeline"
        minSdk = 29
        targetSdk = 34
        versionCode = 5
        versionName = "1.4"

        // The Finger Recognition Model runs with PyTorch, whose library is large:
        // ship it for 64-bit ARM phones only.
        ndk {
            abiFilters += "arm64-v8a"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // A debug build installs next to the released app instead of asking to replace it,
            // which Android refuses because the two are signed with different keys.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Without keystore.properties the release APK is left unsigned.
            // It is never signed with the debug key.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
        }
    }

    buildFeatures {
        viewBinding = true
    }

    androidResources {
        // The model is read straight from the APK.
        noCompress += "pt"
    }

    packaging {
        // Compressed in the APK and unpacked when the app is installed: PyTorch's library is
        // 76 MB otherwise.
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    // Kotlin & Android core libs
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")

    // Preferences (Options screen)
    implementation("androidx.preference:preference-ktx:1.2.1")

    // Runs the YOLO26-based Finger Recognition Model (TorchScript .pt) on the phone
    implementation("org.pytorch:pytorch_android:2.1.0")

    // Reads the path of the fingertip as handwriting (air writing). Its model is not in the
    // APK: the library downloads it on the phone the first time it is needed.
    implementation("com.google.mlkit:digital-ink-recognition:19.0.0")

    // Testing
    testImplementation("junit:junit:4.13.2")

    // Tests that run on a phone: ML Kit has no version for a computer
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
}
