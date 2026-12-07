package com.example.mandarinchat.utils

import com.hankcs.hanlp.HanLP
import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType

/**
 * Utilidades para convertir texto chino a pinyin
 * Mantiene las palabras juntas usando segmentación
 */
object PinyinUtils {
    private val pinyinFormat = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITH_TONE_MARK
        vCharType = HanyuPinyinVCharType.WITH_U_UNICODE
    }
    
    /**
     * Convierte un texto chino a pinyin manteniendo las palabras juntas
     * Usa HanLP para segmentar palabras primero, luego convierte a pinyin
     * 
     * @param chineseText Texto en chino
     * @return Lista de pares (palabra_china, pinyin_de_la_palabra)
     */
    fun chineseToPinyinGrouped(chineseText: String): List<Pair<String, String>> {
        if (chineseText.isBlank() || !isChinese(chineseText)) {
            return emptyList()
        }
        
        try {
            // Usar HanLP para segmentar el texto en palabras
            val segments = HanLP.segment(chineseText)
            val result = mutableListOf<Pair<String, String>>()
            
            segments.forEach { term ->
                val word = term.word
                val pinyin = wordToPinyin(word)
                if (word.isNotBlank() && pinyin.isNotBlank()) {
                    result.add(Pair(word, pinyin))
                }
            }
            
            return result
        } catch (e: Exception) {
            android.util.Log.e("PinyinUtils", "Error al convertir a pinyin: ${e.message}", e)
            // Fallback: convertir carácter por carácter
            return fallbackCharByChar(chineseText)
        }
    }
    
    /**
     * Convierte una palabra china a pinyin
     * El pinyin de una palabra debe estar junto sin espacios
     */
    private fun wordToPinyin(word: String): String {
        val pinyinList = mutableListOf<String>()
        
        word.forEach { char ->
            val pinyin = charToPinyin(char)
            if (pinyin.isNotEmpty()) {
                pinyinList.add(pinyin)
            }
        }
        
        // Unir sin espacios para mantener la palabra junta (ej: "shénme" no "shén me")
        return pinyinList.joinToString("")
    }
    
    /**
     * Convierte un carácter chino a pinyin
     */
    private fun charToPinyin(char: Char): String {
        if (!isChinese(char)) {
            return char.toString()
        }
        
        return try {
            val pinyinArray = PinyinHelper.toHanyuPinyinStringArray(char, pinyinFormat)
            pinyinArray?.firstOrNull() ?: ""
        } catch (e: Exception) {
            ""
        }
    }
    
    /**
     * Fallback: convierte carácter por carácter cuando HanLP falla
     */
    private fun fallbackCharByChar(text: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        
        text.forEach { char ->
            if (isChinese(char)) {
                val pinyin = charToPinyin(char)
                if (pinyin.isNotEmpty()) {
                    result.add(Pair(char.toString(), pinyin))
                }
            }
        }
        
        return result
    }
    
    /**
     * Genera pinyin alineado con el texto chino para mostrar en UI
     * Retorna una lista de pares (caracter_chino, pinyin_de_ese_caracter)
     * El pinyin completo de cada palabra se muestra debajo de todos los caracteres de la palabra
     */
    fun chineseToPinyinAligned(chineseText: String): List<Pair<String, String>> {
        val grouped = chineseToPinyinGrouped(chineseText)
        val result = mutableListOf<Pair<String, String>>()
        
        // Expandir las palabras agrupadas a caracteres individuales
        grouped.forEach { (word, wordPinyin) ->
            // El pinyin de la palabra está junto (ej: "shénme")
            // Para cada carácter de la palabra, asignamos el mismo pinyin
            // Esto permite que el pinyin se extienda sobre todos los caracteres
            word.forEach { char ->
                result.add(Pair(char.toString(), wordPinyin))
            }
        }
        
        return result
    }
    
    /**
     * Retorna las palabras agrupadas para facilitar el wrapping por palabras
     */
    fun getWordsWithPinyin(chineseText: String): List<Pair<String, String>> {
        return chineseToPinyinGrouped(chineseText)
    }
    
    /**
     * Retorna información sobre cómo están agrupadas las palabras
     * Útil para determinar dónde separar visualmente
     */
    fun getWordBoundaries(chineseText: String): List<IntRange> {
        val grouped = chineseToPinyinGrouped(chineseText)
        val boundaries = mutableListOf<IntRange>()
        var currentPos = 0
        
        grouped.forEach { (word, _) ->
            boundaries.add(IntRange(currentPos, currentPos + word.length - 1))
            currentPos += word.length
        }
        
        return boundaries
    }
    
    /**
     * Genera pinyin como string simple (palabras separadas por espacios)
     */
    fun chineseToPinyinString(chineseText: String): String {
        val grouped = chineseToPinyinGrouped(chineseText)
        return grouped.joinToString(" ") { it.second }
    }
    
    /**
     * Verifica si un carácter es chino
     */
    private fun isChinese(char: Char): Boolean {
        val codePoint = char.code
        return (codePoint in 0x4E00..0x9FFF) || // CJK Unified Ideographs
               (codePoint in 0x3400..0x4DBF) || // CJK Extension A
               (codePoint in 0xF900..0xFAFF) || // CJK Compatibility Ideographs
               (codePoint in 0x20000..0x2A6DF) || // CJK Extension B
               (codePoint >= 0x2A700 && codePoint <= 0x2B81F) // CJK Extension C, D
    }
    
    /**
     * Verifica si un texto contiene caracteres chinos
     */
    private fun isChinese(text: String): Boolean {
        return text.any { isChinese(it) }
    }
}

