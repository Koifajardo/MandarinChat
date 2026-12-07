package com.example.mandarinchat.api

import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Servicio API para DeepSeek con Context Caching
 * 
 * Endpoint: https://api.deepseek.com/v1/chat/completions
 * 
 * Context Caching: Para aprovechar el caché, enviamos todo el historial
 * de mensajes en cada solicitud. Esto permite que DeepSeek reutilice
 * partes repetitivas y reduzca costos hasta en un 90%.
 */
interface DeepSeekApiService {
    @POST("chat/completions")
    suspend fun sendMessage(
        @Header("Authorization") authorization: String,
        @Body request: DeepSeekRequest
    ): DeepSeekResponse
}

data class DeepSeekRequest(
    val model: String = "deepseek-chat",
    val messages: List<ChatMessage>,
    val temperature: Double = 0.7,
    val stream: Boolean = false
)

data class ChatMessage(
    val role: String, // "user" o "assistant"
    val content: String
)

data class DeepSeekResponse(
    val id: String,
    val choices: List<Choice>,
    val usage: Usage?
)

data class Choice(
    val message: ChatMessage,
    val finish_reason: String?
)

data class Usage(
    val prompt_tokens: Int,
    val completion_tokens: Int,
    val total_tokens: Int,
    val prompt_cache_hit_tokens: Int? = null, // Tokens que resultaron en acierto de caché
    val prompt_cache_miss_tokens: Int? = null // Tokens que no resultaron en acierto de caché
)

