package com.example.mandarinchat.tts

import android.content.Context
import android.media.MediaPlayer
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.*
import java.security.MessageDigest
import com.example.mandarinchat.tts.EnhancedSystemTts
import com.example.mandarinchat.tts.OnnxRuntimeTts
import com.example.mandarinchat.tts.TencentTts
import com.example.mandarinchat.preferences.TtsPreferences

/**
 * TTS Manager que intenta usar el TTS del sistema primero,
 * y si falla, usa una solución alternativa offline
 */
class TtsManager(private val context: Context) {
    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false
    private var onUtteranceComplete: (() -> Unit)? = null
    private var isSpeaking = false
    private var useOfflineMode = false // Si true, usar modo offline
    private var useEnhancedSystemTts = false // Si true, usar Enhanced System TTS
    private var useOnnxRuntime = false // Si true, usar ONNX Runtime TTS
    private var useTencentTts = false // Si true, usar Tencent Cloud TTS
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var mediaPlayer: MediaPlayer? = null
    private var enhancedSystemTts: EnhancedSystemTts? = null
    private var onnxRuntimeTts: OnnxRuntimeTts? = null
    private var tencentTts: TencentTts? = null
    private val cacheDir: File by lazy {
        File(context.cacheDir, "tts_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    fun initialize(onInit: (Boolean) -> Unit) {
        Log.d("TtsManager", "Inicializando TTS offline...")
        Log.d("TtsManager", "Versión de Android: ${Build.VERSION.SDK_INT}")
        Log.d("TtsManager", "Fabricante: ${Build.MANUFACTURER}")
        Log.d("TtsManager", "Modelo: ${Build.MODEL}")
        
        // Verificar preferencias del usuario
        val preferredMode = TtsPreferences.getTtsMode(context)
        Log.d("TtsManager", "Modo TTS preferido: $preferredMode")
        
        when (preferredMode) {
            "tencent" -> {
                // Inicializar Tencent Cloud TTS
                Log.i("TtsManager", "=== INICIALIZANDO TTS: Tencent Cloud TTS ===")
                tencentTts = TencentTts(context)
                
                if (tencentTts?.isConfigured() == true) {
                    Log.i("TtsManager", "✓ Tencent Cloud TTS configurado correctamente")
                    Log.i("TtsManager", "→ Motor TTS activo: Tencent Cloud (alta calidad)")
                    useTencentTts = true
                    isInitialized = true
                    onInit(true)
                } else {
                    Log.w("TtsManager", "✗ Credenciales de Tencent Cloud no configuradas")
                    Log.i("TtsManager", "→ Configura SECRET_ID, SECRET_KEY y APP_ID en local.properties")
                    Log.i("TtsManager", "→ Cambiando automáticamente a: TTS Online con caché (fallback)")
                    enableOfflineMode()
                    onInit(true)
                }
            }
            "onnx" -> {
                // Inicializar ONNX Runtime TTS (alta calidad offline)
                Log.i("TtsManager", "=== INICIALIZANDO TTS: ONNX Runtime (Offline) ===")
                onnxRuntimeTts = OnnxRuntimeTts(context)
                
                // Verificar si el modelo está disponible antes de intentar inicializar
                if (onnxRuntimeTts?.isModelAvailable() != true) {
                    Log.w("TtsManager", "✗ Modelo ONNX no encontrado en assets/")
                    Log.i("TtsManager", "   Para usar ONNX Runtime TTS, coloca onnx_tts_model.onnx en app/src/main/assets/")
                    Log.i("TtsManager", "→ Cambiando automáticamente a: Enhanced System TTS (fallback)")
                    
                    // Intentar Enhanced System TTS como fallback
                    enhancedSystemTts = EnhancedSystemTts(context)
                    enhancedSystemTts?.initialize { enhancedSuccess ->
                        if (enhancedSuccess) {
                            Log.i("TtsManager", "✓ Enhanced System TTS inicializado como fallback")
                            useEnhancedSystemTts = true
                            isInitialized = true
                            onInit(true)
                        } else {
                            Log.w("TtsManager", "✗ Enhanced System TTS también no disponible")
                            Log.i("TtsManager", "→ Usando: TTS Online con caché (fallback final)")
                            enableOfflineMode()
                            onInit(true)
                        }
                    }
                    return
                }
                
                onnxRuntimeTts?.initialize { success ->
                    if (success) {
                        Log.i("TtsManager", "✓ ONNX Runtime TTS inicializado correctamente")
                        Log.i("TtsManager", "→ Motor TTS activo: ONNX Runtime (alta calidad offline)")
                        useOnnxRuntime = true
                        isInitialized = true
                        onInit(true)
                    } else {
                        Log.w("TtsManager", "✗ ONNX Runtime TTS falló al inicializar")
                        Log.i("TtsManager", "→ Cambiando a: Enhanced System TTS (fallback)")
                        
                        // Intentar Enhanced System TTS como fallback
                        enhancedSystemTts = EnhancedSystemTts(context)
                        enhancedSystemTts?.initialize { enhancedSuccess ->
                            if (enhancedSuccess) {
                                Log.i("TtsManager", "✓ Enhanced System TTS inicializado como fallback")
                                useEnhancedSystemTts = true
                                isInitialized = true
                                onInit(true)
                            } else {
                                Log.w("TtsManager", "✗ Enhanced System TTS también no disponible")
                                Log.i("TtsManager", "→ Usando: TTS Online con caché (fallback final)")
                                enableOfflineMode()
                                onInit(true)
                            }
                        }
                    }
                }
            }
            "enhanced" -> {
                // Inicializar Enhanced System TTS (mejor calidad)
                Log.i("TtsManager", "=== INICIALIZANDO TTS: Enhanced System TTS ===")
                enhancedSystemTts = EnhancedSystemTts(context)
                enhancedSystemTts?.initialize { success ->
                    if (success) {
                        Log.i("TtsManager", "✓ Enhanced System TTS inicializado correctamente")
                        Log.i("TtsManager", "→ Motor TTS activo: Enhanced System TTS (mejor calidad)")
                        useEnhancedSystemTts = true
                        isInitialized = true
                        onInit(true)
                    } else {
                        Log.w("TtsManager", "✗ Enhanced System TTS no disponible, usando fallback")
                        enableOfflineMode()
                        onInit(true)
                    }
                }
            }
            else -> {
                // TTS Online (por defecto)
                Log.i("TtsManager", "=== INICIALIZANDO TTS: Online con caché ===")
                enableOfflineMode()
                onInit(true)
            }
        }
    }
    
    private fun initializeWithSpecificEngines(onInit: (Boolean) -> Unit) {
        Log.d("TtsManager", "Intento 2: Inicializando con motores específicos...")
        
        val ttsEngines = mutableListOf<String?>()
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            // Para Xiaomi, probar motores específicos
            if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) || 
                Build.MANUFACTURER.equals("Redmi", ignoreCase = true)) {
                Log.d("TtsManager", "Detectado dispositivo Xiaomi, agregando motores específicos...")
                // Motor TTS de Xiaomi (Mi AI Speech Engine)
                ttsEngines.add("com.xiaomi.mibrain.speech")
                ttsEngines.add("com.miui.speech")
                // Google TTS
                ttsEngines.add("com.google.android.tts")
                // Otros motores comunes en China
                ttsEngines.add("com.baidu.duersdk.opensdk")
            } else {
                // Para otros dispositivos, Google TTS primero
                ttsEngines.add("com.google.android.tts")
            }
        }
        
        // Intentar inicializar con cada motor hasta que uno funcione
        if (ttsEngines.isNotEmpty()) {
            tryInitializeWithEngine(ttsEngines, 0, onInit)
        } else {
            // Si no hay motores específicos, ya falló la inicialización simple
            Log.e("TtsManager", "No hay más motores para intentar")
            onInit(false)
        }
    }
    
    private fun tryInitializeWithEngine(
        engines: List<String?>,
        index: Int,
        onInit: (Boolean) -> Unit
    ) {
        if (index >= engines.size) {
            Log.e("TtsManager", "Todos los motores TTS fallaron")
            Log.e("TtsManager", "Posibles causas:")
            Log.e("TtsManager", "  1. Ningún motor TTS está instalado en el dispositivo")
            Log.e("TtsManager", "  2. Problema de permisos (verificar permisos de la app)")
            Log.e("TtsManager", "  3. Motor TTS bloqueado por MIUI (verificar ajustes de seguridad)")
            Log.e("TtsManager", "  4. Motor TTS no disponible en esta versión de Android")
            
            // Intentar una última vez con el motor por defecto sin especificar nada
            Log.d("TtsManager", "Último intento: inicializando sin especificar motor...")
            try {
                textToSpeech = TextToSpeech(context) { status ->
                    Log.d("TtsManager", "Último intento callback recibido con status: $status")
                    Log.d("TtsManager", "TextToSpeech.SUCCESS = ${TextToSpeech.SUCCESS}")
                    Log.d("TtsManager", "TextToSpeech.ERROR = ${TextToSpeech.ERROR}")
                    if (status == TextToSpeech.SUCCESS) {
                        handleInitStatus(status, onInit)
                    } else {
                        Log.e("TtsManager", "Último intento también falló con status: $status")
                        onInit(false)
                    }
                }
            } catch (e: Exception) {
                Log.e("TtsManager", "Error en último intento: ${e.message}", e)
                // Si todos los intentos fallan, activar modo offline
                Log.w("TtsManager", "Todos los motores TTS fallaron, activando modo offline...")
                enableOfflineMode()
                onInit(true) // Devolver true para que los iconos aparezcan
            }
            return
        }
        
        val engine = engines[index]
        Log.d("TtsManager", "Intentando inicializar con motor: ${engine ?: "por defecto"} (${index + 1}/${engines.size})")
        
        try {
            // Liberar cualquier instancia anterior
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
            
            textToSpeech = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && engine != null) {
                // Motor específico (requiere String no-null)
                Log.d("TtsManager", "Creando TextToSpeech con motor específico: $engine")
                TextToSpeech(context, { status ->
                    Log.d("TtsManager", "Motor '${engine}' callback recibido con status: $status")
                    Log.d("TtsManager", "TextToSpeech.SUCCESS = ${TextToSpeech.SUCCESS}")
                    Log.d("TtsManager", "TextToSpeech.ERROR = ${TextToSpeech.ERROR}")
                    if (status == TextToSpeech.SUCCESS) {
                        Log.d("TtsManager", "Motor '${engine}' inicializado correctamente")
                        handleInitStatus(status, onInit)
                    } else {
                        // Este motor falló, intentar el siguiente después de un pequeño retraso
                        Log.w("TtsManager", "Motor '${engine}' falló con status: $status, intentando siguiente...")
                        // Pequeño retraso antes de intentar el siguiente motor
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            tryInitializeWithEngine(engines, index + 1, onInit)
                        }, 100)
                    }
                }, engine)
            } else {
                // Motor por defecto (sin especificar engine)
                Log.d("TtsManager", "Creando TextToSpeech con motor por defecto")
                TextToSpeech(context) { status ->
                    Log.d("TtsManager", "Motor por defecto callback recibido con status: $status")
                    Log.d("TtsManager", "TextToSpeech.SUCCESS = ${TextToSpeech.SUCCESS}")
                    Log.d("TtsManager", "TextToSpeech.ERROR = ${TextToSpeech.ERROR}")
                    if (status == TextToSpeech.SUCCESS) {
                        Log.d("TtsManager", "Motor por defecto inicializado correctamente")
                        handleInitStatus(status, onInit)
                    } else {
                        // Este motor falló, intentar el siguiente después de un pequeño retraso
                        Log.w("TtsManager", "Motor por defecto falló con status: $status, intentando siguiente...")
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            tryInitializeWithEngine(engines, index + 1, onInit)
                        }, 100)
                    }
                }
            }
            
            // Si textToSpeech es null, intentar siguiente motor
            if (textToSpeech == null) {
                Log.w("TtsManager", "No se pudo crear instancia de TTS con motor '${engine ?: "por defecto"}', intentando siguiente...")
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    tryInitializeWithEngine(engines, index + 1, onInit)
                }, 100)
            }
        } catch (e: Exception) {
            Log.e("TtsManager", "Error al inicializar motor '${engine ?: "por defecto"}': ${e.message}", e)
            Log.e("TtsManager", "Stack trace:", e)
            // Intentar siguiente motor después de un pequeño retraso
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                tryInitializeWithEngine(engines, index + 1, onInit)
            }, 100)
        }
    }
    
    private fun handleInitStatus(status: Int, onInit: (Boolean) -> Unit) {
        Log.d("TtsManager", "handleInitStatus llamado con status: $status")
        Log.d("TtsManager", "TextToSpeech.SUCCESS = ${TextToSpeech.SUCCESS}")
        Log.d("TtsManager", "TextToSpeech.ERROR = ${TextToSpeech.ERROR}")
        
        // Verificar motores TTS disponibles si es posible
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && textToSpeech != null) {
            try {
                val engines = textToSpeech?.engines
                Log.d("TtsManager", "Motores TTS disponibles: ${engines?.size ?: 0}")
                engines?.forEach { engine ->
                    Log.d("TtsManager", "  - ${engine.name} (${engine.label})")
                }
            } catch (e: Exception) {
                Log.w("TtsManager", "No se pudieron listar motores TTS: ${e.message}")
            }
        }
        
        if (status == TextToSpeech.SUCCESS) {
            Log.d("TtsManager", "TTS SUCCESS, configurando idioma...")
            
            // Verificar que textToSpeech no sea null
            if (textToSpeech == null) {
                Log.e("TtsManager", "ERROR: textToSpeech es null después de SUCCESS")
                isInitialized = false
                onInit(false)
                return
            }
            
            // Intentar usar chino simplificado primero (mejor soporte)
            var result = textToSpeech?.setLanguage(Locale.SIMPLIFIED_CHINESE)
            Log.d("TtsManager", "Resultado setLanguage(SIMPLIFIED_CHINESE): $result")
            Log.d("TtsManager", "LANG_AVAILABLE = ${TextToSpeech.LANG_AVAILABLE}")
            Log.d("TtsManager", "LANG_COUNTRY_AVAILABLE = ${TextToSpeech.LANG_COUNTRY_AVAILABLE}")
            Log.d("TtsManager", "LANG_COUNTRY_VAR_AVAILABLE = ${TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE}")
            Log.d("TtsManager", "LANG_MISSING_DATA = ${TextToSpeech.LANG_MISSING_DATA}")
            Log.d("TtsManager", "LANG_NOT_SUPPORTED = ${TextToSpeech.LANG_NOT_SUPPORTED}")
            
            // Considerar el TTS como inicializado si el idioma está disponible o si al menos un idioma funciona
            var languageAvailable = false
            
            if (result == TextToSpeech.LANG_AVAILABLE || 
                result == TextToSpeech.LANG_COUNTRY_AVAILABLE || 
                result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE) {
                Log.d("TtsManager", "Chino simplificado disponible y configurado correctamente")
                languageAvailable = true
            } else if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w("TtsManager", "Chino simplificado no disponible. Intentando chino tradicional...")
                // Intentar con chino tradicional
                result = textToSpeech?.setLanguage(Locale.TRADITIONAL_CHINESE)
                Log.d("TtsManager", "Resultado setLanguage(TRADITIONAL_CHINESE): $result")
                
                if (result == TextToSpeech.LANG_AVAILABLE || 
                    result == TextToSpeech.LANG_COUNTRY_AVAILABLE || 
                    result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE) {
                    Log.d("TtsManager", "Chino tradicional disponible y configurado correctamente")
                    languageAvailable = true
                } else if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.w("TtsManager", "Chino tradicional no disponible. Intentando chino genérico...")
                    // Intentar con chino genérico
                    result = textToSpeech?.setLanguage(Locale.CHINESE)
                    Log.d("TtsManager", "Resultado setLanguage(CHINESE): $result")
                    
                    if (result == TextToSpeech.LANG_AVAILABLE || 
                        result == TextToSpeech.LANG_COUNTRY_AVAILABLE || 
                        result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE) {
                        Log.d("TtsManager", "Chino genérico disponible y configurado correctamente")
                        languageAvailable = true
                    } else if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Log.w("TtsManager", "Chino no disponible. Intentando con inglés como fallback...")
                        // Intentar con inglés como fallback (aunque no sea ideal, permite que el TTS funcione)
                        result = textToSpeech?.setLanguage(Locale.ENGLISH)
                        Log.d("TtsManager", "Resultado setLanguage(ENGLISH): $result")
                        
                        if (result == TextToSpeech.LANG_AVAILABLE || 
                            result == TextToSpeech.LANG_COUNTRY_AVAILABLE || 
                            result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE) {
                            Log.w("TtsManager", "Usando inglés como fallback (no ideal para chino, pero TTS funcionará)")
                            languageAvailable = true
                        } else {
                            Log.e("TtsManager", "ERROR: Ningún idioma está disponible")
                        }
                    }
                }
            }
            
            // Si al menos un idioma está disponible, inicializar el TTS
            if (languageAvailable || result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                // Configurar parámetros para mejor calidad de voz
                // Velocidad más natural (1.0 es normal, 0.95-1.05 suena más natural)
                textToSpeech?.setSpeechRate(1.0f)
                // Pitch ligeramente más bajo para sonar más natural (0.9-1.1 es rango normal)
                textToSpeech?.setPitch(0.95f)
                
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                        Log.d("TtsManager", "TTS empezó a hablar")
                    }

                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        Log.d("TtsManager", "TTS terminó de hablar")
                        onUtteranceComplete?.invoke()
                    }

                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                        Log.e("TtsManager", "Error en TTS durante reproducción")
                        onUtteranceComplete?.invoke()
                    }
                })
                
                isInitialized = true
                Log.d("TtsManager", "TTS inicializado correctamente. isInitialized = true")
                onInit(true)
            } else {
                Log.e("TtsManager", "ERROR: No se pudo configurar ningún idioma")
                isInitialized = false
                onInit(false)
            }
        } else {
            Log.e("TtsManager", "Error al inicializar TTS: status = $status")
            Log.e("TtsManager", "Posibles causas:")
            Log.e("TtsManager", "  - Motor TTS no instalado")
            Log.e("TtsManager", "  - Error en la inicialización del motor")
            Log.e("TtsManager", "  - Permisos insuficientes")
            isInitialized = false
            onInit(false)
        }
    }

    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        if (!isInitialized) {
            Log.e("TtsManager", "TTS no inicializado")
            onComplete?.invoke()
            return
        }

        val preferredMode = TtsPreferences.getTtsMode(context)
        Log.d("TtsManager", "Modo TTS preferido: $preferredMode, tencentTts=${tencentTts != null}, onnxTts=${onnxRuntimeTts != null}, enhancedTts=${enhancedSystemTts != null}")
        
        if (preferredMode == "tencent") {
            if (tencentTts == null) {
                tencentTts = TencentTts(context)
            }
            if (tencentTts?.isConfigured() == true) {
                Log.i("TtsManager", "🔊 Reproduciendo con: Tencent Cloud TTS")
                scope.launch {
                    speakWithTencent(text, onComplete)
                }
                return
            }
        }
        
        if (preferredMode == "onnx") {
            if (onnxRuntimeTts == null) {
                onnxRuntimeTts = OnnxRuntimeTts(context)
            }
            if (onnxRuntimeTts != null) {
                Log.i("TtsManager", "🔊 Reproduciendo con: ONNX Runtime TTS")
                scope.launch {
                    speakWithOnnxRuntime(text, onComplete)
                }
                return
            }
        }
        
        if (preferredMode == "enhanced") {
            if (enhancedSystemTts == null) {
                enhancedSystemTts = EnhancedSystemTts(context)
            }
            if (enhancedSystemTts != null) {
                Log.i("TtsManager", "🔊 Reproduciendo con: Enhanced System TTS")
                enhancedSystemTts?.speak(text, onComplete)
                return
            }
        }
        
        if (useOfflineMode || textToSpeech == null) {
            Log.i("TtsManager", "🔊 Reproduciendo con: TTS Online (APIs con caché)")
            if (textToSpeech == null && !useOfflineMode) {
                enableOfflineMode()
            }
            scope.launch {
                speakOffline(text, onComplete)
            }
            return
        }

        // Detener cualquier reproducción anterior
        stop()
        
        onUtteranceComplete = onComplete

        // Los parámetros de velocidad y pitch ya están configurados en initialize()
        // pero los reconfiguramos aquí para asegurar que estén correctos
        textToSpeech?.setSpeechRate(1.0f) // Velocidad normal (más natural)
        textToSpeech?.setPitch(0.95f) // Pitch ligeramente más bajo (más natural)

        val utteranceId = System.currentTimeMillis().toString()

        // Usar parámetros Bundle para mejor control (API 21+)
        val params = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            android.os.Bundle().apply {
                // Agregar parámetros adicionales si es necesario
            }
        } else {
            null
        }

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            textToSpeech?.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                params,
                utteranceId
            )
        } else {
            textToSpeech?.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null
            )
        }

        if (result == TextToSpeech.ERROR) {
            Log.e("TtsManager", "Error al reproducir texto, cambiando a modo offline")
            enableOfflineMode()
            scope.launch {
                speakOffline(text, onComplete)
            }
        } else {
            Log.d("TtsManager", "Reproduciendo: ${text.take(30)}...")
        }
    }

    /**
     * Reproduce texto usando siempre TTS Online, ignorando las preferencias del usuario
     */
    fun speakOnline(text: String, onComplete: (() -> Unit)? = null) {
        if (!isInitialized) {
            Log.e("TtsManager", "TTS no inicializado")
            onComplete?.invoke()
            return
        }

        // Siempre usar TTS Online, ignorando preferencias
        Log.i("TtsManager", "🔊 Reproduciendo con: TTS Online (forzado)")
        Log.d("TtsManager", "Texto: ${text.take(50)}...")
        scope.launch {
            speakOffline(text, onComplete)
        }
    }

    // Preparaciones en curso o terminadas, pendientes de reproducir
    private val preparations = java.util.concurrent.ConcurrentHashMap<String, Job>()

    /**
     * Prepara el audio de [text] en segundo plano SIN reproducirlo, para que
     * [speakPrepared] pueda reproducirlo al instante más tarde.
     * Solo los motores que guardan un archivo (Tencent y TTS online con caché) lo precargan;
     * el TTS del sistema y ONNX no tienen nada que precargar.
     */
    fun prepare(text: String) {
        if (!isInitialized || text.isBlank() || preparations.containsKey(text)) return
        val mode = TtsPreferences.getTtsMode(context)

        val job = scope.launch {
            try {
                val file = File(cacheDir, generateFileName(text))
                if (file.exists() && file.length() > 100) return@launch

                if (mode == "tencent") {
                    if (tencentTts == null) tencentTts = TencentTts(context)
                    if (tencentTts?.isConfigured() == true) {
                        val data = withContext(Dispatchers.IO) { tencentTts?.synthesize(text) }
                        if (data != null && data.isNotEmpty()) {
                            withContext(Dispatchers.IO) { file.writeBytes(data) }
                        }
                        return@launch
                    }
                }

                // Mismo criterio que speak(): solo el modo online usa archivo
                if (mode != "onnx" && mode != "enhanced" && (useOfflineMode || textToSpeech == null)) {
                    downloadTtsAudio(text, file)
                }
            } catch (e: Exception) {
                Log.e("TtsManager", "Error preparando audio: ${e.message}", e)
            }
        }
        preparations[text] = job
    }

    /**
     * Reproduce [text] cuando termine su preparación (si no hubo preparación, reproduce directamente).
     * Devuelve el Job de la espera: cancelarlo evita que el audio salga más tarde.
     */
    fun speakPrepared(text: String, onComplete: (() -> Unit)? = null): Job {
        val preparation = preparations.remove(text)
        return scope.launch {
            preparation?.join()
            speak(text, onComplete)
        }
    }

    fun stop() {
        textToSpeech?.stop()
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        isSpeaking = false
        onUtteranceComplete?.invoke()
        onUtteranceComplete = null
    }

    fun isCurrentlySpeaking(): Boolean = isSpeaking
    
    fun isInitialized(): Boolean = isInitialized
    
    fun checkLanguage(): Int? {
        return textToSpeech?.setLanguage(Locale.SIMPLIFIED_CHINESE)
    }

    fun release() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isInitialized = false
        scope.cancel()
    }
    
    /**
     * Habilita el modo offline (útil cuando el TTS del sistema no funciona)
     */
    fun enableOfflineMode() {
        useOfflineMode = true
        isInitialized = true
        Log.d("TtsManager", "Modo offline habilitado")
    }
    
    /**
     * Usa Tencent Cloud TTS para sintetizar texto (alta calidad online)
     */
    private suspend fun speakWithTencent(text: String, onComplete: (() -> Unit)?) {
        if (tencentTts == null || !useTencentTts) {
            Log.e("TtsManager", "Tencent Cloud TTS no disponible")
            onComplete?.invoke()
            return
        }
        
        isSpeaking = true
        Log.i("TtsManager", "→ [Tencent TTS] Sintetizando: ${text.take(50)}...")
        
        try {
            val fileName = generateFileName(text)
            val audioFile = File(cacheDir, fileName)
            
            if (audioFile.exists() && audioFile.length() > 100 && isAudioFileValid(audioFile)) {
                Log.i("TtsManager", "✓ [Tencent TTS] Audio encontrado en caché (${audioFile.length()} bytes)")
                withContext(Dispatchers.Main) {
                    playAudioFile(audioFile) {
                        isSpeaking = false
                        onComplete?.invoke()
                    }
                }
            } else {
                val audioData = tencentTts?.synthesize(text)
                
                if (audioData != null && audioData.isNotEmpty()) {
                    Log.i("TtsManager", "✓ [Tencent TTS] Audio generado: ${audioData.size} bytes")
                    audioFile.writeBytes(audioData)
                    
                    withContext(Dispatchers.Main) {
                        playAudioFile(audioFile) {
                            Log.d("TtsManager", "✓ [Tencent TTS] Reproducción completada")
                            isSpeaking = false
                            onComplete?.invoke()
                        }
                    }
                } else {
                    Log.w("TtsManager", "✗ [Tencent TTS] No se generó audio")
                    isSpeaking = false
                    onComplete?.invoke()
                }
            }
        } catch (e: Exception) {
            Log.e("TtsManager", "✗ [Tencent TTS] Error: ${e.message}", e)
            isSpeaking = false
            onComplete?.invoke()
        }
    }
    
    /**
     * Usa ONNX Runtime TTS para sintetizar texto (alta calidad offline)
     */
    private suspend fun speakWithOnnxRuntime(text: String, onComplete: (() -> Unit)?) {
        if (onnxRuntimeTts == null || !useOnnxRuntime) {
            Log.e("TtsManager", "ONNX Runtime TTS no disponible")
            onComplete?.invoke()
            return
        }
        
        isSpeaking = true
        Log.i("TtsManager", "→ [ONNX Runtime] Sintetizando: ${text.take(50)}...")
        
        try {
            // Intentar sintetizar con ONNX Runtime
            val audioData = onnxRuntimeTts?.synthesize(text)
            
            if (audioData != null && audioData.isNotEmpty()) {
                Log.i("TtsManager", "✓ [ONNX Runtime] Audio generado: ${audioData.size} bytes")
                // Reproducir audio usando AudioTrack
                withContext(Dispatchers.Main) {
                    onnxRuntimeTts?.playAudio(audioData) {
                        Log.d("TtsManager", "✓ [ONNX Runtime] Reproducción completada")
                        isSpeaking = false
                        onComplete?.invoke()
                    }
                }
            } else {
                Log.w("TtsManager", "✗ [ONNX Runtime] No generó audio (modelo no configurado)")
                isSpeaking = false
                onComplete?.invoke()
            }
        } catch (e: Exception) {
            Log.e("TtsManager", "✗ [ONNX Runtime] Error: ${e.message}", e)
            isSpeaking = false
            onComplete?.invoke()
        }
    }
    
    /**
     * Modo offline: usa API TTS online con caché local
     * Después de la primera descarga, funciona completamente offline
     */
    private suspend fun speakOffline(text: String, onComplete: (() -> Unit)?) {
        if (!isInitialized) {
            onComplete?.invoke()
            return
        }

        isSpeaking = true
        Log.i("TtsManager", "→ [TTS Online] Generando audio para: ${text.take(50)}...")
        
        try {
            // Generar nombre de archivo único basado en el texto
            val fileName = generateFileName(text)
            val audioFile = File(cacheDir, fileName)
            
            // Verificar si el audio ya está en caché y es válido
            if (audioFile.exists() && audioFile.length() > 100) { // Al menos 100 bytes
                Log.i("TtsManager", "✓ [TTS Online] Audio encontrado en caché (${audioFile.length()} bytes)")
                // Verificar que el archivo no esté corrupto intentando reproducirlo
                if (isAudioFileValid(audioFile)) {
                    playAudioFile(audioFile, onComplete)
                } else {
                    Log.w("TtsManager", "✗ [TTS Online] Archivo en caché corrupto, descargando de nuevo...")
                    audioFile.delete()
                    downloadAndPlay(text, audioFile, onComplete)
                }
            } else {
                // Descargar audio desde API TTS online
                Log.i("TtsManager", "→ [TTS Online] Descargando desde API (primera vez)...")
                downloadAndPlay(text, audioFile, onComplete)
            }
        } catch (e: Exception) {
            Log.e("TtsManager", "Error en modo offline: ${e.message}", e)
            isSpeaking = false
            onComplete?.invoke()
        }
    }
    
    /**
     * Genera un nombre de archivo único basado en el texto
     */
    private fun generateFileName(text: String): String {
        val md = MessageDigest.getInstance("MD5")
        val hash = md.digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        return "tts_${hash}.mp3"
    }
    
    /**
     * Descarga audio TTS desde una API online alternativa (no-Google)
     * Usa múltiples APIs como fallback
     */
    private suspend fun downloadTtsAudio(text: String, outputFile: File): Boolean = withContext(Dispatchers.IO) {
        // Intentar con diferentes APIs TTS
        val apis = listOf(
            ::downloadFromTtsMaker,
            ::downloadFromResponsiveVoice,
            ::downloadFromVoiceRSS
        )
        
        for ((index, api) in apis.withIndex()) {
            val apiName = when (index) {
                0 -> "TTSMaker"
                1 -> "ResponsiveVoice"
                2 -> "VoiceRSS"
                else -> "API desconocida"
            }
            try {
                Log.d("TtsManager", "→ [TTS Online] Intentando con $apiName...")
                if (api(text, outputFile)) {
                    Log.i("TtsManager", "✓ [TTS Online] Descarga exitosa desde $apiName")
                    return@withContext true
                } else {
                    Log.w("TtsManager", "✗ [TTS Online] $apiName falló, intentando siguiente API...")
                }
            } catch (e: Exception) {
                Log.w("TtsManager", "✗ [TTS Online] Error con $apiName: ${e.message}")
            }
        }
        
        Log.e("TtsManager", "✗ [TTS Online] Todas las APIs fallaron")
        false
    }
    
    /**
     * Intenta descargar desde TTSMaker (API gratuita)
     */
    private suspend fun downloadFromTtsMaker(text: String, outputFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val encodedText = URLEncoder.encode(text, "UTF-8")
            // Usar API de TTSMaker (gratuita, no requiere API key)
            val url = "https://ttsmaker.com/api/tts?text=$encodedText&lang=zh-CN&speed=1.0"
            
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")
            connection.setRequestProperty("Accept", "audio/mpeg, audio/*, */*")
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.connect()
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val contentType = connection.contentType ?: ""
                Log.d("TtsManager", "[TTSMaker] Content-Type: $contentType")
                
                // Si el content-type es texto, es un error
                if (contentType.startsWith("text/")) {
                    val errorMessage = connection.inputStream.bufferedReader().use { it.readText() }
                    Log.e("TtsManager", "[TTSMaker] Error: $errorMessage")
                    return@withContext false
                }
                
                val inputStream: InputStream = connection.inputStream
                val outputStream = FileOutputStream(outputFile)
                
                inputStream.use { input ->
                    outputStream.use { output ->
                        input.copyTo(output)
                    }
                }
                
                return@withContext validateAudioFile(outputFile)
            }
            false
        } catch (e: Exception) {
            Log.w("TtsManager", "Error con TTSMaker: ${e.message}")
            false
        }
    }
    
    /**
     * Intenta descargar desde ResponsiveVoice (API gratuita)
     */
    private suspend fun downloadFromResponsiveVoice(text: String, outputFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val encodedText = URLEncoder.encode(text, "UTF-8")
            // ResponsiveVoice tiene una API gratuita
            val url = "https://code.responsivevoice.org/getvoice.php?t=$encodedText&tl=zh-CN&sv=&vn=&pitch=0.5&rate=0.5&vol=1"
            
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")
            connection.setRequestProperty("Referer", "https://responsivevoice.org/")
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.connect()
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val contentType = connection.contentType ?: ""
                Log.d("TtsManager", "[ResponsiveVoice] Content-Type: $contentType")
                
                if (contentType.startsWith("text/")) {
                    return@withContext false
                }
                
                val inputStream: InputStream = connection.inputStream
                val outputStream = FileOutputStream(outputFile)
                
                inputStream.use { input ->
                    outputStream.use { output ->
                        input.copyTo(output)
                    }
                }
                
                return@withContext validateAudioFile(outputFile)
            }
            false
        } catch (e: Exception) {
            Log.w("TtsManager", "Error con ResponsiveVoice: ${e.message}")
            false
        }
    }
    
    /**
     * Intenta descargar desde VoiceRSS (requiere API key válida)
     */
    private suspend fun downloadFromVoiceRSS(text: String, outputFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val encodedText = URLEncoder.encode(text, "UTF-8")
            // VoiceRSS requiere una API key válida (no funciona con "demo")
            // Por ahora, solo intentamos si hay una key configurada
            val apiKey = "demo" // En producción, usar una key real
            val url = "https://api.voicerss.org/?key=$apiKey&hl=zh-cn&src=$encodedText&f=44khz_16bit_mono&c=mp3"
            
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")
            connection.setRequestProperty("Accept", "audio/mpeg, audio/*, */*")
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.connect()
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val contentType = connection.contentType ?: ""
                Log.d("TtsManager", "[VoiceRSS] Content-Type: $contentType")
                
                if (contentType.startsWith("text/")) {
                    val errorMessage = connection.inputStream.bufferedReader().use { it.readText() }
                    Log.e("TtsManager", "VoiceRSS error: $errorMessage")
                    return@withContext false
                }
                
                val inputStream: InputStream = connection.inputStream
                val outputStream = FileOutputStream(outputFile)
                
                inputStream.use { input ->
                    outputStream.use { output ->
                        input.copyTo(output)
                    }
                }
                
                return@withContext validateAudioFile(outputFile)
            }
            false
        } catch (e: Exception) {
            Log.w("TtsManager", "Error con VoiceRSS: ${e.message}")
            false
        }
    }
    
    /**
     * Valida que un archivo de audio sea válido
     */
    private fun validateAudioFile(outputFile: File): Boolean {
        if (!outputFile.exists() || outputFile.length() < 100) {
            Log.e("TtsManager", "Archivo de audio vacío o muy pequeño (${outputFile.length()} bytes)")
            outputFile.delete()
            return false
        }
        
        // Verificar header del archivo
        return try {
            val isValid = outputFile.inputStream().use { input ->
                val header = ByteArray(4)
                val bytesRead = input.read(header)
                if (bytesRead < 4) {
                    false
                } else {
                    val headerStr = header.joinToString("") { "%02x".format(it) }
                    Log.d("TtsManager", "Header del archivo: $headerStr")
                    // MP3 empieza con FF o ID3, WAV con RIFF, OGG con OggS
                    headerStr.startsWith("ff") || 
                    headerStr.startsWith("494433") || // ID3
                    headerStr.startsWith("52494646") || // RIFF (WAV)
                    headerStr.startsWith("4f676753") // OggS (OGG)
                }
            }
            
            if (isValid) {
                Log.d("TtsManager", "Audio válido descargado: ${outputFile.absolutePath} (${outputFile.length()} bytes)")
                true
            } else {
                Log.e("TtsManager", "Archivo descargado no es un archivo de audio válido")
                outputFile.delete()
                false
            }
        } catch (e: Exception) {
            Log.e("TtsManager", "Error al validar archivo: ${e.message}", e)
            outputFile.delete()
            false
        }
    }
    
    /**
     * Verifica si un archivo de audio es válido
     */
    private fun isAudioFileValid(audioFile: File): Boolean {
        return try {
            val testPlayer = MediaPlayer()
            testPlayer.setDataSource(audioFile.absolutePath)
            testPlayer.prepare()
            testPlayer.release()
            true
        } catch (e: Exception) {
            Log.w("TtsManager", "Archivo de audio inválido: ${e.message}")
            false
        }
    }
    
    /**
     * Descarga y reproduce audio
     */
    private suspend fun downloadAndPlay(text: String, audioFile: File, onComplete: (() -> Unit)?) {
        val downloaded = downloadTtsAudio(text, audioFile)
        if (downloaded && audioFile.exists() && audioFile.length() > 100) {
            Log.i("TtsManager", "✓ [TTS Online] Audio descargado y guardado en caché (${audioFile.length()} bytes)")
            playAudioFile(audioFile, onComplete)
        } else {
            Log.e("TtsManager", "✗ [TTS Online] Error al descargar audio o archivo inválido")
            isSpeaking = false
            onComplete?.invoke()
        }
    }
    
    /**
     * Reproduce un archivo de audio
     */
    private fun playAudioFile(audioFile: File, onComplete: (() -> Unit)?) {
        try {
            // Detener cualquier reproducción anterior
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
            
            Log.d("TtsManager", "Preparando reproducción de: ${audioFile.absolutePath} (${audioFile.length()} bytes)")
            
            mediaPlayer = MediaPlayer().apply {
                setOnErrorListener { _, what, extra ->
                    Log.e("TtsManager", "Error en MediaPlayer: what=$what, extra=$extra")
                    isSpeaking = false
                    release()
                    mediaPlayer = null
                    onComplete?.invoke()
                    true
                }
                
                setOnCompletionListener {
                    Log.i("TtsManager", "✓ [TTS Online] Reproducción completada")
                    isSpeaking = false
                    release()
                    mediaPlayer = null
                    onComplete?.invoke()
                }
                
                setDataSource(audioFile.absolutePath)
                prepareAsync() // Usar prepareAsync en lugar de prepare
                
                setOnPreparedListener {
                    Log.i("TtsManager", "▶ [TTS Online] Reproduciendo audio desde caché")
                    start()
                }
            }
        } catch (e: Exception) {
            Log.e("TtsManager", "Error al reproducir archivo de audio: ${e.message}", e)
            Log.e("TtsManager", "Ruta del archivo: ${audioFile.absolutePath}")
            Log.e("TtsManager", "Tamaño del archivo: ${audioFile.length()} bytes")
            Log.e("TtsManager", "Archivo existe: ${audioFile.exists()}")
            isSpeaking = false
            mediaPlayer?.release()
            mediaPlayer = null
            onComplete?.invoke()
        }
    }
}

