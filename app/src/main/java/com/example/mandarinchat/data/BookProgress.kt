package com.example.mandarinchat.data

/**
 * Modelo de datos para guardar el progreso de lectura de un libro EPUB
 */
data class BookProgress(
    val bookPath: String,
    val bookTitle: String,
    val currentPage: Int = 1,
    val currentSentenceIndex: Int = 0,
    val translatedMessagesJson: String? = null, // JSON serializado de las frases traducidas de la página actual
    val pagesProgressJson: String? = null // JSON serializado de un mapa: Map<Int, PageProgress> donde la clave es el número de página
)

/**
 * Progreso de una página específica
 */
data class PageProgress(
    val pageNumber: Int,
    val sentenceIndex: Int, // Índice de la última frase cargada
    val translatedMessagesJson: String // JSON serializado de las frases traducidas de esta página
)
