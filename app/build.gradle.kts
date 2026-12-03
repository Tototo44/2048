plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Chaque construction sur GitHub augmente le numéro de version,
// pour que la nouvelle version s'installe par-dessus l'ancienne (sans perdre les trophées).
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.thomas.jeu2048"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.thomas.jeu2048"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        create("jeu2048") {
            storeFile = file("jeu2048.jks")
            storePassword = "jeu2048"
            keyAlias = "jeu2048"
            keyPassword = "jeu2048"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("jeu2048")
        }
        debug {
            signingConfig = signingConfigs.getByName("jeu2048")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
