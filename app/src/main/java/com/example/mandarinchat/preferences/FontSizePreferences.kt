package com.example.mandarinchat.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.unit.sp

/**
 * Gestiona las preferencias de tamaño de fuente del usuario
 */
object FontSizePreferences {
    private const val PREFS_NAME = "font_size_preferences"
    private const val KEY_FONT_SIZE = "font_size"
    private const val DEFAULT_FONT_SIZE = 16f // Tamaño por defecto en sp
    
    // Opciones de tamaño de fuente
    enum class FontSize(val label: String, val size: Float) {
        SMALL("Pequeño", 12f),
        MEDIUM("Medio", 16f),
        LARGE("Grande", 20f),
        EXTRA_LARGE("Muy Grande", 24f);
        
        companion object {
            fun fromSize(size: Float): FontSize {
                return values().find { it.size == size } ?: MEDIUM
            }
        }
    }
    
    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Obtiene el tamaño de fuente preferido
     * @return Tamaño en sp
     */
    fun getFontSize(context: Context): Float {
        return getSharedPreferences(context).getFloat(KEY_FONT_SIZE, DEFAULT_FONT_SIZE)
    }
    
    /**
     * Establece el tamaño de fuente preferido
     */
    fun setFontSize(context: Context, size: Float) {
        getSharedPreferences(context).edit()
            .putFloat(KEY_FONT_SIZE, size)
            .apply()
    }
    
    /**
     * Obtiene el FontSize enum actual
     */
    fun getFontSizeEnum(context: Context): FontSize {
        return FontSize.fromSize(getFontSize(context))
    }
    
    /**
     * Establece el tamaño de fuente usando el enum
     */
    fun setFontSize(context: Context, fontSize: FontSize) {
        setFontSize(context, fontSize.size)
    }
}

