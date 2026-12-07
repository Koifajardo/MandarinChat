package com.example.mandarinchat.data

/**
 * Representa una frase individual dentro de un mensaje
 */
data class Sentence(
    val text: String,
    val explanation: String? = null, // Explicación cacheada
    val isLoadingExplanation: Boolean = false,
    val explanationError: String? = null, // Error al cargar explicación (para permitir reintento)
    val isExplanationVisible: Boolean = false // Si la explicación está visible u oculta
)

