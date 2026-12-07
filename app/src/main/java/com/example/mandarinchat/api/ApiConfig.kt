package com.example.mandarinchat.api

import com.example.mandarinchat.BuildConfig

/**
 * Configuración de las APIs externas.
 *
 * Las credenciales NO se guardan en el repositorio. Se leen de `local.properties`
 * (que está en .gitignore) y se inyectan en tiempo de compilación mediante
 * `BuildConfig`. Consulta el README para saber cómo configurarlas:
 *
 * ```
 * DEEPSEEK_API_KEY=tu_api_key
 * TENCENT_SECRET_ID=tu_secret_id
 * TENCENT_SECRET_KEY=tu_secret_key
 * TENCENT_APP_ID=tu_app_id
 * ```
 */
object ApiConfig {
    val DEEPSEEK_API_KEY: String = BuildConfig.DEEPSEEK_API_KEY
    const val BASE_URL = "https://api.deepseek.com/v1/"

    // Tencent Cloud TTS credentials
    // Obtén estas credenciales desde: https://console.cloud.tencent.com/cam/capi
    val TENCENT_SECRET_ID: String = BuildConfig.TENCENT_SECRET_ID
    val TENCENT_SECRET_KEY: String = BuildConfig.TENCENT_SECRET_KEY
    val TENCENT_APP_ID: Long = BuildConfig.TENCENT_APP_ID
    const val TENCENT_TTS_REGION = "ap-singapore" // Región (ap-beijing, ap-shanghai, ap-singapore, etc.)

    // IMPORTANTE: Si tu SecretId es de la consola china (yun.tencent.com), usa false
    // Si tu SecretId es de la consola internacional (console.tencentcloud.com), usa true
    const val TENCENT_USE_INTL_ENDPOINT = false // Cambia a false si usas consola china
}
