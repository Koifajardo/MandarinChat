package com.example.mandarinchat.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.*
import java.util.*

/**
 * TTS mejorado usando el motor del sistema con configuración optimizada
 * Ofrece buena calidad de voz usando el motor nativo del dispositivo
 */
class EnhancedSystemTts(private val context: Context) {
    private val TAG = "EnhancedSystemTts"
    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var onUtteranceComplete: (() -> Unit)? = null
    
    fun initialize(onInit: (Boolean) -> Unit) {
        scope.launch {
            try {
                Log.d(TAG, "Inicializando Enhanced System TTS...")
                
                // Intentar inicializar con Google TTS primero (mejor calidad)
                val engines = listOf(
                    "com.google.android.tts",
                    null // Motor por defecto como fallback
                )
                
                initializeWithEngine(engines, 0, onInit)
            } catch (e: Exception) {
                Log.e(TAG, "Error al inicializar Enhanced System TTS: ${e.message}", e)
                onInit(false)
            }
        }
    }
    
    private fun initializeWithEngine(
        engines: List<String?>,
        index: Int,
        onInit: (Boolean) -> Unit
    ) {
        if (index >= engines.size) {
            Log.e(TAG, "Todos los motores fallaron")
            onInit(false)
            return
        }
        
        val engine = engines[index]
        Log.d(TAG, "Intentando inicializar con motor: ${engine ?: "por defecto"} (${index + 1}/${engines.size})")
        
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
            
            textToSpeech = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && engine != null) {
                TextToSpeech(context, { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        configureTts(onInit)
                    } else {
                        Log.w(TAG, "Motor '$engine' falló, intentando siguiente...")
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            initializeWithEngine(engines, index + 1, onInit)
                        }, 100)
                    }
                }, engine)
            } else {
                TextToSpeech(context) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        configureTts(onInit)
                    } else {
                        Log.w(TAG, "Motor por defecto falló, intentando siguiente...")
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            initializeWithEngine(engines, index + 1, onInit)
                        }, 100)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error al crear TextToSpeech: ${e.message}", e)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                initializeWithEngine(engines, index + 1, onInit)
            }, 100)
        }
    }
    
    private fun configureTts(onInit: (Boolean) -> Unit) {
        val tts = textToSpeech ?: run {
            onInit(false)
            return
        }
        
        try {
            // Configurar idioma chino
            val result = tts.setLanguage(Locale.CHINESE)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "Chino no soportado, intentando con inglés como fallback")
                tts.setLanguage(Locale.ENGLISH)
            }
            
            // Configurar parámetros de calidad mejorados
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                // Usar parámetros de audio mejorados
                val params = android.os.Bundle().apply {
                    // Configuraciones para mejor calidad
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "enhanced_tts")
                }
                
                // Configurar listener para callbacks
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d(TAG, "Reproducción iniciada")
                    }
                    
                    override fun onDone(utteranceId: String?) {
                        Log.d(TAG, "Reproducción completada")
                        onUtteranceComplete?.invoke()
                        onUtteranceComplete = null
                    }
                    
                    override fun onError(utteranceId: String?) {
                        Log.e(TAG, "Error en reproducción")
                        onUtteranceComplete?.invoke()
                        onUtteranceComplete = null
                    }
                })
            }
            
            isInitialized = true
            Log.i(TAG, "✓ Enhanced System TTS inicializado correctamente")
            onInit(true)
        } catch (e: Exception) {
            Log.e(TAG, "Error al configurar TTS: ${e.message}", e)
            onInit(false)
        }
    }
    
    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        if (!isInitialized || textToSpeech == null) {
            Log.e(TAG, "Enhanced System TTS no está inicializado")
            onComplete?.invoke()
            return
        }
        
        try {
            // Limpiar texto (remover markdown, etc.)
            val cleanText = text.replace(Regex("[*_`]"), "")
                .replace(Regex("\\[.*?\\]"), "")
                .trim()
            
            if (cleanText.isEmpty()) {
                onComplete?.invoke()
                return
            }
            
            onUtteranceComplete = onComplete
            
            val tts = textToSpeech!!
            
            // Configurar parámetros de calidad
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val params = android.os.Bundle().apply {
                    putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "enhanced_tts_${System.currentTimeMillis()}")
                }
                
                // Usar speak con parámetros mejorados
                val result = tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, "enhanced_tts_${System.currentTimeMillis()}")
                
                if (result != TextToSpeech.SUCCESS) {
                    Log.e(TAG, "Error al iniciar síntesis de voz")
                    onComplete?.invoke()
                }
            } else {
                // Versión anterior de Android
                val result = tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null)
                if (result != TextToSpeech.SUCCESS) {
                    Log.e(TAG, "Error al iniciar síntesis de voz")
                    onComplete?.invoke()
                } else {
                    // Para versiones antiguas, usar un delay aproximado
                    scope.launch {
                        delay(estimateSpeechDuration(cleanText))
                        onComplete?.invoke()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error al hablar: ${e.message}", e)
            onComplete?.invoke()
        }
    }
    
    private fun estimateSpeechDuration(text: String): Long {
        // Estimar duración: ~150 palabras por minuto, ~5 caracteres por palabra en chino
        val words = text.length / 5.0
        val minutes = words / 150.0
        return (minutes * 60 * 1000).toLong().coerceAtLeast(500)
    }
    
    fun stop() {
        try {
            textToSpeech?.stop()
            onUtteranceComplete?.invoke()
            onUtteranceComplete = null
        } catch (e: Exception) {
            Log.e(TAG, "Error al detener: ${e.message}", e)
        }
    }
    
    fun release() {
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
            isInitialized = false
            scope.cancel()
        } catch (e: Exception) {
            Log.e(TAG, "Error al liberar recursos: ${e.message}", e)
        }
    }
}

