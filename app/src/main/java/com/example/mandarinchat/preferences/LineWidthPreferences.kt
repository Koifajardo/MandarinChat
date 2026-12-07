package com.example.mandarinchat.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * Gestiona las preferencias de ancho de línea para el texto chino
 */
object LineWidthPreferences {
    private const val PREFS_NAME = "line_width_preferences"
    private const val KEY_LINE_WIDTH_PERCENT = "line_width_percent"
    private const val DEFAULT_LINE_WIDTH_PERCENT = 70 // 70% por defecto (valor actual)
    
    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Obtiene el porcentaje de ancho de línea preferido
     * @return Porcentaje (0-100)
     */
    fun getLineWidthPercent(context: Context): Int {
        return getSharedPreferences(context).getInt(KEY_LINE_WIDTH_PERCENT, DEFAULT_LINE_WIDTH_PERCENT)
    }
    
    /**
     * Establece el porcentaje de ancho de línea preferido
     * @param percent Porcentaje (0-100)
     */
    fun setLineWidthPercent(context: Context, percent: Int) {
        val clampedPercent = percent.coerceIn(30, 100) // Limitar entre 30% y 100%
        getSharedPreferences(context).edit()
            .putInt(KEY_LINE_WIDTH_PERCENT, clampedPercent)
            .apply()
    }
    
    /**
     * Obtiene el factor de ancho de línea (0.0-1.0)
     */
    fun getLineWidthFactor(context: Context): Float {
        return getLineWidthPercent(context) / 100f
    }
}

