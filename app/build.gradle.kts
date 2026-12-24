plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.santiyetakip.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.santiyetakip.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    // GitHub'da derlenirken imza anahtarı gizli değişkenlerden gelir.
    // Android Studio'da "Generate Signed APK" penceresi kullanılır, burası boş kalır.
    val anahtarYolu: String? = System.getenv("SANTIYE_KEYSTORE_PATH")
    signingConfigs {
        if (anahtarYolu != null) create("asil") {
            storeFile = file(anahtarYolu)
            storePassword = System.getenv("SANTIYE_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("SANTIYE_KEY_ALIAS")
            keyPassword = System.getenv("SANTIYE_KEY_PASSWORD")
        }
    }
    buildTypes {
        debug {
            // Deneme sürümü ayrı uygulama olarak kurulur, asıl sürümle çakışmaz.
            applicationIdSuffix = ".deneme"
            versionNameSuffix = "-deneme"
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("asil")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
