plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "app.monavi"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.monavi"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.0.0"
    }

    // Firma de subida a Play (Play App Signing guarda la llave final). La llave NUNCA va en el
    // repositorio: sale de variables de entorno (secretos de GitHub) o de ~/.gradle/gradle.properties.
    fun secret(name: String): String? =
        System.getenv(name)?.takeIf { it.isNotBlank() } ?: providers.gradleProperty(name).orNull
    val uploadStore = secret("MONAVI_UPLOAD_STORE_FILE")
    signingConfigs {
        if (uploadStore != null) {
            create("upload") {
                storeFile = file(uploadStore)
                storePassword = secret("MONAVI_UPLOAD_STORE_PASSWORD")
                keyAlias = secret("MONAVI_UPLOAD_KEY_ALIAS")
                keyPassword = secret("MONAVI_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Con la llave de subida, firmado para Play. Sin ella, `-PmonaviSmokeTest` lo firma con la
            // llave de debug solo para la prueba de humo en el emulador (nunca se sube a Play).
            signingConfig = when {
                uploadStore != null -> signingConfigs.getByName("upload")
                providers.gradleProperty("monaviSmokeTest").isPresent -> signingConfigs.getByName("debug")
                else -> null
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            // Robolectric necesita los recursos (fuentes, drawables) para las capturas.
            isIncludeAndroidResources = true
            all {
                it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
                // Robolectric baja android-all en tiempo de prueba: mismo espejo de Maven Central.
                it.systemProperties["robolectric.dependency.repo.url"] = "https://maven-central.storage-download.googleapis.com/maven2"
                it.systemProperties["roborazzi.output.dir"] = rootProject.file("screenshots-ui").absolutePath
            }
        }
    }
}

roborazzi {
    // Las capturas de diseño quedan en android/screenshots-ui/ para revisarlas a mano.
    outputDir.set(rootProject.file("screenshots-ui"))
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.core:core-splashscreen:1.0.1")
    // Bloqueo con huella/rostro/PIN (BiometricLock de iOS) y su FragmentActivity.
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    // Premios y facturas (grupo E): cámara para el QR de la DGI (CameraX + ML Kit con el modelo
    // incluido, sin Play Services), texto de facturas en PDF (ML Kit OCR) y el QR del código de canje (ZXing).
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.zxing:core:3.5.3")

    // Widgets de la pantalla de inicio ("Tu día", Presupuestos, Escanear factura) con Glance
    // (WidgetKit de iOS): app.monavi.system.widgets.
    implementation("androidx.glance:glance-appwidget:1.1.1")

    implementation(platform("io.github.jan-tennert.supabase:bom:3.0.3"))
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:functions-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")
    implementation("io.ktor:ktor-client-okhttp:3.0.3")
    // Google Play Billing (suscripciones MonAvi Pro).
    implementation("com.android.billingclient:billing-ktx:8.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Capturas de pantalla (Roborazzi + Robolectric) de los componentes de diseño.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.32.2")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
