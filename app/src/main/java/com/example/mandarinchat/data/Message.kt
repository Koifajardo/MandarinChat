package com.example.mandarinchat.data

import java.util.Date

data class Message(
    val text: String,
    val isUser: Boolean, // true si es del usuario, false si es de la IA
    val timestamp: Long = System.currentTimeMillis(),
    val originalUserMessage: String? = null, // Para mensajes de IA, guarda el mensaje original del usuario
    val sentences: List<Sentence> = emptyList(), // Frases separadas del mensaje
    val translatedText: String? = null, // Traducción al chino si el mensaje original estaba en español
    val isTranslating: Boolean = false // Si está traduciendo el mensaje
)

