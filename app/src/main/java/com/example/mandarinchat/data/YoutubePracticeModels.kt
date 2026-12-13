package com.example.mandarinchat.data

/**
 * Palabra o expresión extraída de los subtítulos de un video.
 * [difficulty] es el nivel HSK (1-6); 7 si la palabra no está en HSK.
 */
data class YoutubePracticeItem(
    val chinese: String,
    val pinyin: String,
    val meaning: String,
    val hskLevel: Int?,
    val difficulty: Int,
    val sourceLine: String,
    /** true = la palabra se ha desmarcado y no entra en el repaso. Por defecto todas están marcadas. */
    val excluded: Boolean = false
)

/**
 * Repaso guardado de un video. [currentIndex] permite continuar por donde se dejó.
 */
data class YoutubePracticeDeck(
    val videoId: String,
    val videoUrl: String,
    val title: String,
    val trackLabel: String,
    val hasPinyin: Boolean,
    val createdAt: Long,
    val items: List<YoutubePracticeItem>,
    val currentIndex: Int = 0
)
