import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Ключ Yandex MapKit SDK хранится в local.properties (файл не попадает в git).
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val mapKitApiKey: String = localProperties.getProperty("MAPKIT_API_KEY", "").trim()

android {
    namespace = "com.example.edu_kt_hw_12"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.edu_kt_hw_12"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "MAPKIT_API_KEY", "\"$mapKitApiKey\"")
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.yandex.maps.mobile)
}