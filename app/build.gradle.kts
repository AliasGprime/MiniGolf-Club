import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun lire(f: File) = Properties().apply { if (f.exists()) f.inputStream().use { load(it) } }

val versions = lire(rootProject.file("version.properties"))

// La clé de signature vit hors du dépôt. Sans elle, les mises à jour ne s'installent pas par-dessus.
val signature = lire(
    file(System.getenv("MINIGOLF_SIGNING") ?: "${System.getProperty("user.home")}/MiniGolfClub-signature/signing.properties"),
)

android {
    namespace = "io.github.aliasgprime.minigolfclub"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.aliasgprime.minigolfclub"
        minSdk = 26
        targetSdk = 37
        versionName = versions.getProperty("versionName")
        versionCode = versions.getProperty("versionCode").toInt()
    }

    signingConfigs {
        if (signature.containsKey("storeFile")) {
            create("release") {
                storeFile = file(signature.getProperty("storeFile"))
                storePassword = signature.getProperty("storePassword")
                keyAlias = signature.getProperty("keyAlias")
                keyPassword = signature.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
