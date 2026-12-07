package com.example.mandarinchat.utils

/**
 * Utilidades para procesamiento de texto
 */
object TextUtils {
    /**
     * Detecta si un carácter es chino
     */
    fun isChinese(char: Char): Boolean {
        val codePoint = char.code
        // Rangos Unicode para caracteres chinos
        return (codePoint in 0x4E00..0x9FFF) || // CJK Unified Ideographs
               (codePoint in 0x3400..0x4DBF) || // CJK Extension A
               (codePoint in 0x20000..0x2A6DF) || // CJK Extension B
               (codePoint in 0x2A700..0x2B73F) || // CJK Extension C
               (codePoint in 0x2B740..0x2B81F) || // CJK Extension D
               (codePoint in 0xF900..0xFAFF) || // CJK Compatibility Ideographs
               (codePoint in 0x2F800..0x2FA1F) // CJK Compatibility Ideographs Supplement
    }
    
    /**
     * Detecta si un texto está en chino (contiene caracteres chinos)
     */
    fun isChinese(text: String): Boolean {
        if (text.isBlank()) return false
        // Verificar si contiene caracteres chinos (rango Unicode para chino)
        return text.any { isChinese(it) }
    }
    
    /**
     * Detecta si un texto está mezclado (contiene caracteres chinos y también caracteres latinos/alfanuméricos)
     * Útil para determinar si un texto necesita traducción aunque contenga chino
     */
    fun isMixed(text: String): Boolean {
        if (text.isBlank()) return false
        val hasChinese = text.any { isChinese(it) }
        if (!hasChinese) return false
        
        // Verificar si también tiene caracteres latinos/alfanuméricos (no solo espacios/puntuación)
        // Caracteres latinos: A-Z, a-z, 0-9 y caracteres acentuados comunes (á, é, í, ó, ú, ñ, etc.)
        val hasLatin = text.any { char ->
            if (isChinese(char)) return@any false
            // Verificar si es letra o dígito latino
            when {
                char.isLetter() -> {
                    // Letras latinas (incluyendo acentuadas) están en rangos específicos
                    val code = char.code
                    code in 0x0041..0x007A || // A-Z, a-z
                    code in 0x00C0..0x024F || // Caracteres latinos extendidos (á, é, í, ó, ú, ñ, etc.)
                    code in 0x1E00..0x1EFF    // Caracteres latinos extendidos adicionales
                }
                char.isDigit() -> true
                else -> false
            }
        }
        
        return hasChinese && hasLatin
    }
    
    /**
     * Separa un texto en frases basándose en signos de puntuación chinos y occidentales
     */
    fun splitIntoSentences(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        
        // Patrones de puntuación: punto, signo de interrogación, exclamación (chinos y occidentales)
        val sentenceEnders = listOf("。", "！", "？", ".", "!", "?")
        
        val sentences = mutableListOf<String>()
        var currentSentence = StringBuilder()
        
        var i = 0
        while (i < text.length) {
            val char = text[i]
            currentSentence.append(char)
            
            // Verificar si es un signo de fin de frase
            val isEndOfSentence = sentenceEnders.any { ender ->
                if (i < text.length - 1) {
                    // Para signos chinos, el siguiente carácter suele ser espacio o inicio de nueva frase
                    if (ender == char.toString()) {
                        // Verificar si el siguiente carácter es espacio, salto de línea, o fin de texto
                        val nextChar = text[i + 1]
                        return@any nextChar == ' ' || nextChar == '\n' || 
                                nextChar == '\t' || i == text.length - 1 ||
                                // Para chino, el siguiente carácter puede ser directamente el inicio de otra frase
                                (ender in listOf("。", "！", "？") && nextChar.isLetterOrDigit())
                    }
                } else if (ender == char.toString()) {
                    // Último carácter del texto
                    return@any true
                }
                false
            }
            
            if (isEndOfSentence) {
                val sentence = currentSentence.toString().trim()
                if (sentence.isNotEmpty()) {
                    sentences.add(sentence)
                }
                currentSentence.clear()
            }
            
            i++
        }
        
        // Agregar la última frase si queda algo
        val remaining = currentSentence.toString().trim()
        if (remaining.isNotEmpty()) {
            sentences.add(remaining)
        }
        
        // Si no se encontraron frases (texto sin puntuación), devolver el texto completo
        return if (sentences.isEmpty()) {
            listOf(text.trim())
        } else {
            sentences
        }
    }
}

