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
        versionCode = 2
        versionName = "1.1"

        // The Finger Recognition Model runs with PyTorch, whose library is large:
        // ship it for 64-bit ARM phones only.
        ndk {
            abiFilters += "arm64-v8a"
        }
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

    kotlinOptions {
        jvmTarget = "1.8"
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

    // Testing
    testImplementation("junit:junit:4.13.2")
}
