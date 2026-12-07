package com.example.mandarinchat.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * Gestiona las preferencias de TTS del usuario
 */
object TtsPreferences {
    private const val PREFS_NAME = "tts_preferences"
    private const val KEY_TTS_MODE = "tts_mode" // "tencent", "onnx", "enhanced" o "online"
    private const val DEFAULT_MODE = "online" // Por defecto usar TTS Online
    
    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Obtiene el modo TTS preferido
     * @return "tencent", "onnx", "enhanced" o "online"
     */
    fun getTtsMode(context: Context): String {
        val mode = getSharedPreferences(context).getString(KEY_TTS_MODE, DEFAULT_MODE) ?: DEFAULT_MODE
        // Migrar usuarios que tenían "tensorflow" a "online"
        if (mode == "tensorflow") {
            setTtsMode(context, DEFAULT_MODE)
            return DEFAULT_MODE
        }
        return mode
    }
    
    /**
     * Establece el modo TTS preferido
     */
    fun setTtsMode(context: Context, mode: String) {
        getSharedPreferences(context).edit()
            .putString(KEY_TTS_MODE, mode)
            .apply()
    }
    
    /**
     * Verifica si se debe usar TTS online
     */
    fun shouldUseOnline(context: Context): Boolean {
        return getTtsMode(context) == "online"
    }
}

