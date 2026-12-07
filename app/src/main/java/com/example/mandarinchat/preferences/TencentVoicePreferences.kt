package com.example.mandarinchat.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * Gestiona las preferencias de voz de Tencent TTS
 */
object TencentVoicePreferences {
    private const val PREFS_NAME = "tencent_voice_preferences"
    private const val KEY_VOICE_TYPE = "voice_type"
    
    /**
     * Voces femeninas disponibles en Tencent Cloud TTS
     * Los códigos son números según la documentación oficial
     */
    enum class TencentVoice(
        val voiceCode: Int,
        val displayName: String,
        val description: String
    ) {
        XIAOXIAO(101027, "小晓 (Xiaoxiao)", "Voz femenina suave y natural, ideal para conversación"),
        XIAOYU(101028, "小语 (Xiaoyu)", "Voz femenina joven y amigable"),
        XIAOYAN(101029, "小燕 (Xiaoyan)", "Voz masculina clara y expresiva"),
        XIAOCHEN(101030, "小辰 (Xiaochen)", "Voz masculina profesional y formal"),
        XIAOMENG(101031, "小梦 (Xiaomeng)", "Voz masculina dulce y cálida"),
        ZHJIAN(101032, "智健 (Zhijian)", "Voz femenina inteligente y natural"),
        HUAXIAOXIAO(101033, "华晓晓 (Huaxiaoxiao)", "Voz femenina estándar de alta calidad");
        
        companion object {
            fun fromVoiceCode(code: Int): TencentVoice {
                return values().find { it.voiceCode == code } ?: XIAOXIAO
            }
        }
    }
    
    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Obtiene la voz de Tencent seleccionada
     */
    fun getTencentVoice(context: Context): TencentVoice {
        val voiceCode = getSharedPreferences(context).getInt(KEY_VOICE_TYPE, TencentVoice.XIAOXIAO.voiceCode)
        return TencentVoice.fromVoiceCode(voiceCode)
    }
    
    /**
     * Establece la voz de Tencent seleccionada
     */
    fun setTencentVoice(context: Context, voice: TencentVoice) {
        getSharedPreferences(context).edit()
            .putInt(KEY_VOICE_TYPE, voice.voiceCode)
            .apply()
    }
}
