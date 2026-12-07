package com.example.mandarinchat.data

/**
 * Representa una tarjeta de hànzì para práctica
 */
data class KanjiCard(
    val kanji: String,
    val pinyin: String,
    val meaning: String,
    val strokes: Int? = null,
    val id: String = System.currentTimeMillis().toString() + "_" + kanji,
    val hskLevel: Int? = null,
    val category: String = "user",
    val lastSeen: Long = 0L,
    val needsReview: Boolean = false
)

/**
 * Resultado de la revisión de una tarjeta por la IA
 */
data class CardReviewResult(
    val card: KanjiCard,
    val hasErrors: Boolean,
    val errors: List<String>,
    val correctedKanji: String? = null,
    val correctedPinyin: String? = null,
    val correctedMeaning: String? = null
)

/**
 * Elemento de vocabulario HSK cargado desde JSON
 */
data class HskWord(
    val simplified: String,
    val traditional: String,
    val pinyin: String,
    val translation: HskTranslation
)

data class HskTranslation(
    val es: String,
    val en: String = ""
)

/**
 * Nivel HSK con sus palabras
 */
data class HskLevelData(
    val level: Int,
    val levelName: String,
    val source: String,
    val count: Int,
    val words: List<HskWord>
)
