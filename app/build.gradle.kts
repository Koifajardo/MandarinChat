import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        FileInputStream(file).use { load(it) }
    }
}

fun localProperty(name: String, default: String = ""): String =
    localProperties.getProperty(name) ?: default

android {
    namespace = "com.example.mandarinchat"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.example.mandarinchat"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "DEEPSEEK_API_KEY", "\"${localProperty("DEEPSEEK_API_KEY")}\"")
        buildConfigField("String", "TENCENT_SECRET_ID", "\"${localProperty("TENCENT_SECRET_ID")}\"")
        buildConfigField("String", "TENCENT_SECRET_KEY", "\"${localProperty("TENCENT_SECRET_KEY")}\"")
        buildConfigField("long", "TENCENT_APP_ID", "${localProperty("TENCENT_APP_ID", "0")}L")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    
    // Configuración para TensorFlow Lite y ONNX
    aaptOptions {
        noCompress("tflite")
        noCompress("lite")
        noCompress("onnx")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    // Iconos extendidos (Style, MenuBook, PlayCircle...) para los botones de la barra del chat
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.coroutines.android)
    
    // TensorFlow Lite para TTS offline
    implementation(libs.tensorflow.lite)
    implementation(libs.tensorflow.lite.select.tf.ops)
    
    // Gson para parsear JSON (baker_mapper.json)
    implementation("com.google.code.gson:gson:2.10.1")
    
    // Pinyin4j para convertir caracteres chinos a pinyin
    implementation(libs.pinyin4j)
    
    // HanLP para segmentación de palabras y conversión a pinyin
    implementation("com.hankcs:hanlp:portable-1.8.4")

    // NewPipeExtractor para leer subtítulos de YouTube (Práctica YouTube)
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")
    
    // ONNX Runtime para TTS offline de mejor calidad
    implementation(libs.onnxruntime)
    
    // JSoup para parsear HTML del EPUB
    implementation("org.jsoup:jsoup:1.17.2")
    
    // Apache Commons Compress para leer archivos ZIP (EPUB es un ZIP)
    implementation("org.apache.commons:commons-compress:1.24.0")
    
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}