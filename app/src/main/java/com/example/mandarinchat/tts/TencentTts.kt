package com.example.mandarinchat.tts

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.example.mandarinchat.api.ApiConfig
import com.example.mandarinchat.preferences.TencentVoicePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * Implementación de Tencent Cloud TTS
 * Documentación: https://cloud.tencent.com/document/product/1073
 */
class TencentTts(private val context: Context) {
    private val cacheDir: File by lazy {
        File(context.cacheDir, "tencent_tts_cache").apply {
            if (!exists()) mkdirs()
        }
    }
    
    private val secretId = ApiConfig.TENCENT_SECRET_ID
    private val secretKey = ApiConfig.TENCENT_SECRET_KEY
    private val appId = ApiConfig.TENCENT_APP_ID
    private val region = ApiConfig.TENCENT_TTS_REGION
    private val useIntlEndpoint = ApiConfig.TENCENT_USE_INTL_ENDPOINT
    
    /**
     * Verifica si las credenciales están configuradas
     * Nota: APP_ID es opcional para algunas APIs de Tencent Cloud
     */
    fun isConfigured(): Boolean {
        return secretId.isNotBlank() && secretKey.isNotBlank()
        // APP_ID es opcional, así que no lo verificamos como requerido
    }
    
    /**
     * Sintetiza texto a audio usando Tencent Cloud TTS
     */
    suspend fun synthesize(text: String, onComplete: (() -> Unit)? = null): ByteArray? = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            Log.e("TencentTts", "Credenciales de Tencent Cloud no configuradas")
            Log.e("TencentTts", "Configura SECRET_ID, SECRET_KEY y APP_ID en local.properties")
            return@withContext null
        }
        
        try {
            // Verificar caché primero
            val cachedFile = getCachedFile(text)
            if (cachedFile.exists() && cachedFile.length() > 100) {
                Log.d("TencentTts", "Audio encontrado en caché")
                return@withContext cachedFile.readBytes()
            }
            
            // Obtener voz seleccionada
            val voice = TencentVoicePreferences.getTencentVoice(context)
            
            // Preparar parámetros
            val timestamp = System.currentTimeMillis() / 1000
            val nonce = Random.nextInt(1000000, 9999999)
            
            val params = mutableMapOf<String, String>()
            params["Action"] = "TextToVoice"
            params["Version"] = "2019-08-23"
            params["Region"] = region
            params["Timestamp"] = timestamp.toString()
            params["Nonce"] = nonce.toString()
            params["SecretId"] = secretId
            params["Text"] = text
            params["SessionId"] = generateSessionId()
            params["ModelType"] = "1" // 1 = estándar, 2 = premium
            // VoiceType se enviará como número en el JSON, pero aquí lo guardamos como string para el Map
            params["VoiceType"] = voice.voiceCode.toString()
            params["Codec"] = "mp3"
            params["Speed"] = "0" // -2 a 2, 0 = velocidad normal
            params["Volume"] = "0" // -10 a 10, 0 = volumen normal
            params["SampleRate"] = "16000" // 8000 o 16000
            
            // Construir JSON
            val jsonBody = buildJsonRequest(params)
            
            // IMPORTANTE: El endpoint depende de qué consola uses:
            // - Consola china (yun.tencent.com): tts.tencentcloudapi.com (sin .intl)
            // - Consola internacional (console.tencentcloud.com): tts.intl.tencentcloudapi.com
            val host = if (useIntlEndpoint) {
                "tts.intl.tencentcloudapi.com"  // Consola internacional
            } else {
                "tts.tencentcloudapi.com"       // Consola china
            }
            val service = "tts"
            
            // Generar firma TC3-HMAC-SHA256
            val authorization = generateTC3Signature(
                method = "POST",
                service = service,
                host = host,
                path = "/",
                payload = jsonBody,
                timestamp = timestamp
            )
            
            // Log para depuración (solo primeros caracteres por seguridad)
            Log.d("TencentTts", "SecretId usado: ${secretId.take(10)}... (longitud: ${secretId.length})")
            Log.d("TencentTts", "Authorization header: ${authorization.take(150)}...")
            Log.d("TencentTts", "Timestamp: $timestamp")
            Log.d("TencentTts", "Region: $region")
            Log.d("TencentTts", "Host: $host")
            Log.d("TencentTts", "JSON Body: $jsonBody")
            
            // Realizar petición
            val url = URL("https://$host/")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Authorization", authorization)
            connection.setRequestProperty("Host", host)
            connection.setRequestProperty("X-TC-Action", "TextToVoice")
            connection.setRequestProperty("X-TC-Version", "2019-08-23")
            // Region puede estar vacío según el ejemplo oficial
            if (region.isNotBlank()) {
                connection.setRequestProperty("X-TC-Region", region)
            }
            connection.setRequestProperty("X-TC-Timestamp", timestamp.toString())
            connection.setRequestProperty("X-TC-RequestClient", "SDK_ANDROID_KOTLIN")
            connection.doOutput = true
            connection.connectTimeout = 30000
            connection.readTimeout = 30000
            
            // Enviar cuerpo
            connection.outputStream.use { output ->
                output.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            
            // Leer respuesta
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val inputStream = connection.inputStream
                val response = inputStream.bufferedReader(Charsets.UTF_8).readText()
                
                Log.d("TencentTts", "Respuesta recibida: ${response.take(200)}")
                
                // Parsear respuesta JSON y extraer audio (base64)
                val audioBase64 = extractAudioFromResponse(response)
                
                if (audioBase64 != null) {
                    val audioData = android.util.Base64.decode(audioBase64, android.util.Base64.DEFAULT)
                    
                    // Guardar en caché
                    cachedFile.writeBytes(audioData)
                    
                    Log.i("TencentTts", "Audio sintetizado exitosamente: ${audioData.size} bytes")
                    return@withContext audioData
                } else {
                    Log.e("TencentTts", "No se pudo extraer audio de la respuesta")
                    Log.e("TencentTts", "Respuesta completa: $response")
                    return@withContext null
                }
            } else {
                val errorStream = connection.errorStream
                val errorResponse = errorStream?.bufferedReader(Charsets.UTF_8)?.readText() ?: "Sin detalles"
                Log.e("TencentTts", "Error HTTP $responseCode: $errorResponse")
                return@withContext null
            }
        } catch (e: Exception) {
            Log.e("TencentTts", "Error al sintetizar audio: ${e.message}", e)
            return@withContext null
        }
    }
    
    /**
     * Genera una firma TC3-HMAC-SHA256 para autenticación (API v3)
     * Basado en el ejemplo oficial de Tencent Cloud
     */
    private fun generateTC3Signature(
        method: String,
        service: String,
        host: String,
        path: String,
        payload: String,
        timestamp: Long
    ): String {
        // Usar UTC para la fecha según el ejemplo oficial
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
        val date = sdf.format(java.util.Date(timestamp * 1000))
        
        val contentType = "application/json; charset=utf-8"
        
        // 1. Crear canonical request
        val canonicalUri = path
        val canonicalQueryString = ""
        val canonicalHeaders = "content-type:$contentType\nhost:$host\n"
        val signedHeaders = "content-type;host"
        
        val hashedRequestPayload = sha256Hex(payload.toByteArray(Charsets.UTF_8))
        
        val canonicalRequest = "$method\n" +
                              "$canonicalUri\n" +
                              "$canonicalQueryString\n" +
                              "$canonicalHeaders\n" +
                              "$signedHeaders\n" +
                              "$hashedRequestPayload"
        
        // 2. Crear string to sign
        val credentialScope = "$date/$service/tc3_request"
        val hashedCanonicalRequest = sha256Hex(canonicalRequest.toByteArray(Charsets.UTF_8))
        val stringToSign = "TC3-HMAC-SHA256\n$timestamp\n$credentialScope\n$hashedCanonicalRequest"
        
        // 3. Calcular signature (usando bytes para la cadena de HMAC)
        val secretDate = hmacSha256("TC3$secretKey".toByteArray(Charsets.UTF_8), date)
        val secretService = hmacSha256(secretDate, service)
        val secretSigning = hmacSha256(secretService, "tc3_request")
        val signatureBytes = hmacSha256(secretSigning, stringToSign)
        val signature = printHexBinary(signatureBytes).lowercase()
        
        // 4. Construir Authorization header
        return "TC3-HMAC-SHA256 Credential=$secretId/$credentialScope, SignedHeaders=$signedHeaders, Signature=$signature"
    }
    
    /**
     * Calcula SHA256 hash y devuelve hexadecimal en minúsculas (según ejemplo oficial)
     */
    private fun sha256Hex(input: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(input)
        return printHexBinary(hash).lowercase()
    }
    
    /**
     * Convierte bytes a hexadecimal en mayúsculas (luego se convierte a minúsculas)
     */
    private fun printHexBinary(data: ByteArray): String {
        val hexCode = "0123456789ABCDEF".toCharArray()
        val r = StringBuilder(data.size * 2)
        for (b in data) {
            r.append(hexCode[(b.toInt() shr 4) and 0xF])
            r.append(hexCode[b.toInt() and 0xF])
        }
        return r.toString()
    }
    
    /**
     * Calcula HMAC-SHA256 y devuelve bytes (para usar como clave en siguiente paso)
     */
    private fun hmacSha256(key: ByteArray, msg: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val secretKeySpec = SecretKeySpec(key, "HmacSHA256")
        mac.init(secretKeySpec)
        return mac.doFinal(msg.toByteArray(Charsets.UTF_8))
    }
    
    /**
     * Construye el JSON para la petición
     */
    private fun buildJsonRequest(params: Map<String, String>): String {
        val voice = TencentVoicePreferences.getTencentVoice(context)
        
        return """
        {
            "Text": "${escapeJson(params["Text"] ?: "")}",
            "SessionId": "${params["SessionId"]}",
            "ModelType": ${params["ModelType"]},
            "VoiceType": ${voice.voiceCode},
            "Codec": "${params["Codec"]}",
            "Speed": ${params["Speed"]},
            "Volume": ${params["Volume"]},
            "SampleRate": ${params["SampleRate"]?.toInt()}
        }
        """.trimIndent()
    }
    
    /**
     * Escapa caracteres especiales para JSON
     */
    private fun escapeJson(text: String): String {
        return text.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t")
    }
    
    /**
     * Extrae el audio (base64) de la respuesta JSON
     */
    private fun extractAudioFromResponse(response: String): String? {
        try {
            // La respuesta de Tencent tiene formato:
            // {"Response":{"Audio":"base64_audio_here",...}}
            val audioStart = response.indexOf("\"Audio\":\"") + 9
            if (audioStart < 9) return null
            
            val audioEnd = response.indexOf("\"", audioStart)
            if (audioEnd < audioStart) return null
            
            return response.substring(audioStart, audioEnd)
        } catch (e: Exception) {
            Log.e("TencentTts", "Error al extraer audio: ${e.message}")
            return null
        }
    }
    
    /**
     * Genera un ID de sesión único
     */
    private fun generateSessionId(): String {
        val timestamp = System.currentTimeMillis()
        val random = Random.nextLong()
        val md = MessageDigest.getInstance("MD5")
        val hash = md.digest("$timestamp$random".toByteArray())
        return hash.joinToString("") { "%02x".format(it) }
    }
    
    /**
     * Obtiene el archivo de caché para un texto
     */
    private fun getCachedFile(text: String): File {
        val md = MessageDigest.getInstance("MD5")
        val voice = TencentVoicePreferences.getTencentVoice(context)
        val hash = md.digest("$text${voice.voiceCode}".toByteArray()).joinToString("") { "%02x".format(it) }
        return File(cacheDir, "tencent_${hash}.mp3")
    }
}
