plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ir.aryanmedia.yado"
    compileSdk = 34

    buildFeatures {
        buildConfig = true
        aidl = true
    }

    defaultConfig {
        applicationId = "ir.aryanmedia.yado2"
        minSdk = 21
        targetSdk = 34
        versionCode = 17
        versionName = "3.2.0"

        val bazaarRsaKey = (System.getenv("YADO_BAZAAR_RSA_PUBLIC_KEY") ?: "")
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .trim()
        buildConfigField("String", "BAZAAR_RSA_PUBLIC_KEY", "\"$bazaarRsaKey\"")
    }

    val ksPath = System.getenv("YADO_KEYSTORE_PATH")
    val ksPass = System.getenv("YADO_KEYSTORE_PASSWORD")
    val keyAliasEnv = System.getenv("YADO_KEY_ALIAS")
    val keyPassEnv = System.getenv("YADO_KEY_PASSWORD")
    val hasReleaseSigning = !ksPath.isNullOrBlank() &&
        !ksPass.isNullOrBlank() &&
        !keyAliasEnv.isNullOrBlank() &&
        !keyPassEnv.isNullOrBlank() &&
        file(ksPath).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(ksPath!!)
                storePassword = ksPass
                keyAlias = keyAliasEnv
                keyPassword = keyPassEnv
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else if (System.getenv("YADO_REQUIRE_RELEASE_SIGNING") == "true") {
                throw GradleException("Missing release signing secrets (YADO_KEYSTORE_PATH, YADO_KEYSTORE_PASSWORD, YADO_KEY_ALIAS, YADO_KEY_PASSWORD)")
            } else {
                // Never silently sign release APKs with the debug keystore; emit unsigned release unless official keystore is provided.
                logger.warn("YADO release signing secrets not set; release build will remain unsigned.")
                null
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    androidResources {
        noCompress += listOf("ogg", "webp", "ttf", "mp4")
    }
}

dependencies {
    // Pure Android SDK (minSdk 21) + native Cafe Bazaar AIDL v3 billing (zero heavy third-party UI/network bloat)
    testImplementation("junit:junit:4.13.2")
}
