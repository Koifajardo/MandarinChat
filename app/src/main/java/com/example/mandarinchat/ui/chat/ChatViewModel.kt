package com.example.mandarinchat.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandarinchat.api.ApiClient
import com.example.mandarinchat.api.ApiConfig
import com.example.mandarinchat.api.ChatMessage as ApiChatMessage
import com.example.mandarinchat.data.Message
import com.example.mandarinchat.data.Sentence
import com.example.mandarinchat.utils.TextUtils
import com.example.mandarinchat.preferences.AiRolePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

class ChatViewModel : ViewModel() {
    companion object {
        // System prompt para explicaciones
        private const val EXPLANATION_SYSTEM_PROMPT = 
            "Eres un experto en enseñanza de chino mandarín. Explicas textos en chino en español, incluyendo siempre el pinyin (pronunciación) de las palabras en el desglose. El pinyin siempre debe ir en negrita."
        
        // Template del prompt de explicación (sin el texto específico)
        private val EXPLANATION_PROMPT_TEMPLATE = """
                    Explica el siguiente texto en chino siguiendo EXACTAMENTE este formato:
                    
                    Primero escribe la traducción de la frase al español, luego el desglose palabra por palabra con:
                       - Caracteres chinos (en negrita con **)
                       - Pinyin de esa palabra (en negrita con **)
                       - Traducción al español
                    
                    REGLAS IMPORTANTES PARA EL PINYIN:
                    - El pinyin SIEMPRE debe estar en negrita usando **pinyin**
                    - El pinyin de una misma palabra NUNCA debe ir separado
                    - Sigue SIEMPRE el formato del ejemplo
                    - Separar los pinyin de una misma palabra es un ERROR 
                    - No poner títulos del tipo "Traducción de la frase al español:" o "1. Primero:" o "2. Segundo:"
                    - Simplemente escribe la traducción seguida del desglose palabra por palabra
                    - Después de una coma haz SIEMPRE un salto de línea
                    
                    EJEMPLO para frase con comas:
                    Me gusta mucho esta ciudad, porque la gente de aquí es muy amable.

                    **我** - **wǒ** - yo
                    **很** - **hěn** - muy
                    **喜欢** - **xǐhuān** - gustar
                    **这个** - **zhège** - este/esta
                    **城市** - **chéngshì** - ciudad
                    **，** - **,** - (pausa/coma en la frase)

                    **因为** - **yīnwèi** - porque
                    **这里** - **zhèlǐ** - aquí
                    **的** - **de** - partícula estructural
                    **人** - **rén** - personas
                    **非常** - **fēicháng** - muy / extremadamente
                    **友好** - **yǒuhǎo** - amables
                    
                    Texto en chino a explicar: %s
                """.trimIndent()
        
        // Instrucción adicional para verificar corrección cuando el texto no fue traducido
        private val VERIFICATION_INSTRUCTION = """
                    
                    IMPORTANTE: Este texto fue escrito directamente por el usuario en chino mandarín. 
                    Antes de explicarlo, verifica si la frase es gramaticalmente correcta y natural. 
                    SOLO si encuentras errores gramaticales, de sintaxis o uso incorrecto de palabras, 
                    indícalos claramente al inicio de tu explicación (antes de la traducción) 
                    con el formato: "⚠️ Corrección: [explicación del error]". 
                    Si la frase es correcta, NO añadas ningún comentario sobre la verificación, 
                    procede directamente con la traducción y el desglose sin mencionar que verificaste.
                """.trimIndent()
    }
    
    private val apiService = ApiClient.deepSeekApiService

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // Estado para la pantalla de detalle
    private val _selectedMessage = MutableStateFlow<Message?>(null)
    val selectedMessage: StateFlow<Message?> = _selectedMessage.asStateFlow()

    // Mapa de explicaciones detalladas por parte: clave = "messageIndex_sentenceIndex_partIndex"
    private val _detailExplanations = MutableStateFlow<Map<String, String>>(emptyMap())
    val detailExplanations: StateFlow<Map<String, String>> = _detailExplanations.asStateFlow()

    // Mapa de estados de carga por parte
    private val _detailLoadingStates = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val detailLoadingStates: StateFlow<Map<String, Boolean>> = _detailLoadingStates.asStateFlow()
    
    // Mapa de estados de visibilidad por parte
    private val _detailVisibility = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val detailVisibility: StateFlow<Map<String, Boolean>> = _detailVisibility.asStateFlow()
    
    // Para DetailScreen (Dialog) - mantener compatibilidad
    private val _detailParts = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val detailParts: StateFlow<List<Pair<String, String>>> = _detailParts.asStateFlow()
    
    private val _isLoadingDetail = MutableStateFlow(false)
    val isLoadingDetail: StateFlow<Boolean> = _isLoadingDetail.asStateFlow()
    
    // Caché de explicaciones por frase
    private val explanationCache = mutableMapOf<String, String>()
    
    // Rol de IA configurado (se puede actualizar desde fuera)
    private var currentAiRole: AiRolePreferences.AiRole = AiRolePreferences.AiRole.ASSISTANT
    
    // Estado para controlar si las respuestas automáticas de la IA están activadas
    private val _autoResponseEnabled = MutableStateFlow(true)
    val autoResponseEnabled: StateFlow<Boolean> = _autoResponseEnabled.asStateFlow()
    
    /**
     * Establece el rol de IA a usar en las conversaciones
     */
    fun setAiRole(role: AiRolePreferences.AiRole) {
        currentAiRole = role
    }
    
    /**
     * Alterna el estado de respuestas automáticas de la IA
     */
    fun toggleAutoResponse() {
        _autoResponseEnabled.value = !_autoResponseEnabled.value
    }

    /**
     * Convierte los mensajes del chat al formato de la API
     * Incluye TODO el historial para aprovechar el Context Caching
     * Agrega un mensaje de sistema al inicio según el rol configurado
     * @param lastUserMessageText Texto del último mensaje del usuario (puede ser traducido)
     */
    private fun convertMessagesToApiFormat(lastUserMessageText: String? = null): List<ApiChatMessage> {
        val systemMessage = ApiChatMessage(
            role = "system",
            content = "${currentAiRole.systemPrompt}\n\nIMPORTANTE: No uses emojis en tus respuestas. Responde solo con texto en chino mandarín."
        )
        
        val conversationMessages = _messages.value.mapIndexed { index, message ->
            val content = if (message.isUser && index == _messages.value.size - 1 && lastUserMessageText != null) {
                // Usar el texto traducido para el último mensaje del usuario
                lastUserMessageText
            } else if (message.isUser && message.translatedText != null) {
                // Usar la traducción si existe
                message.translatedText
            } else {
                // Usar el texto original
                message.text
            }
            ApiChatMessage(
                role = if (message.isUser) "user" else "assistant",
                content = content
            )
        }
        
        return listOf(systemMessage) + conversationMessages
    }

    fun sendMessage(text: String) {
        if (text.isBlank()) return

        // Verificar que la API key esté configurada
        if (ApiConfig.DEEPSEEK_API_KEY.isBlank()) {
            _error.value = "Por favor, configura tu API key de DeepSeek en local.properties"
            return
        }

        // Detectar si el mensaje está en español, chino puro, o mezclado
        val isChinese = TextUtils.isChinese(text)
        val isMixed = TextUtils.isMixed(text)
        val isSpanish = !isChinese || isMixed // Traducir si no tiene chino O si está mezclado
        
        // Si está en chino puro (sin mezclar), separar en frases directamente
        val initialSentences = if (isChinese && !isMixed) {
            TextUtils.splitIntoSentences(text).map { sentenceText ->
                Sentence(text = sentenceText.trim())
            }
        } else {
            emptyList()
        }
        
        // Agregar mensaje del usuario (inicialmente sin traducción)
        val userMessage = Message(
            text = text,
            isUser = true,
            isTranslating = isSpanish,
            sentences = initialSentences
        )
        _messages.value = _messages.value + userMessage
        _error.value = null

        viewModelScope.launch {
            _isLoading.value = true
            try {
                var textToSend = text
                
                // Si está en español o mezclado, traducirlo al chino primero
                if (isSpanish) {
                    val translationResponse = apiService.sendMessage(
                        authorization = "Bearer ${ApiConfig.DEEPSEEK_API_KEY}",
                        request = com.example.mandarinchat.api.DeepSeekRequest(
                            model = "deepseek-chat",
                            messages = listOf(
                                ApiChatMessage(
                                    role = "system",
                                    content = "Eres un traductor profesional de español a chino mandarín. Traduce el texto al chino de forma natural y fluida."
                                ),
                                ApiChatMessage(
                                    role = "user",
                                    content = "Traduce al chino mandarín: $text"
                                )
                            ),
                            temperature = 0.7
                        )
                    )
                    
                    if (translationResponse.choices.isNotEmpty()) {
                        val translatedText = translationResponse.choices[0].message.content
                        textToSend = translatedText
                        
                        // Actualizar el mensaje del usuario con la traducción
                        val messages = _messages.value.toMutableList()
                        val lastIndex = messages.size - 1
                        if (lastIndex >= 0 && messages[lastIndex].isUser) {
                            // Separar la traducción en frases
                            val sentences = TextUtils.splitIntoSentences(translatedText).map { sentenceText ->
                                Sentence(text = sentenceText.trim())
                            }
                            messages[lastIndex] = messages[lastIndex].copy(
                                translatedText = translatedText,
                                isTranslating = false,
                                sentences = sentences
                            )
                            _messages.value = messages
                        }
                    }
                }

                // Solo solicitar respuesta de la IA si las respuestas automáticas están activadas
                if (_autoResponseEnabled.value) {
                    // Convertir todo el historial de mensajes (usando el texto traducido si existe)
                    // Esto permite aprovechar el Context Caching de DeepSeek
                    val apiMessages = convertMessagesToApiFormat(textToSend)

                    val response = apiService.sendMessage(
                        authorization = "Bearer ${ApiConfig.DEEPSEEK_API_KEY}",
                        request = com.example.mandarinchat.api.DeepSeekRequest(
                            model = "deepseek-chat",
                            messages = apiMessages,
                            temperature = 0.7
                        )
                    )

                    if (response.choices.isNotEmpty()) {
                        val aiResponse = response.choices[0].message.content
                        // Separar la respuesta en frases
                        val sentences = TextUtils.splitIntoSentences(aiResponse).map { sentenceText ->
                            Sentence(text = sentenceText.trim())
                        }
                        val aiMessage = Message(
                            text = aiResponse,
                            isUser = false,
                            originalUserMessage = textToSend,
                            sentences = sentences
                        )
                        _messages.value = _messages.value + aiMessage

                        // Log del uso del caché si está disponible
                        response.usage?.let { usage ->
                            val cacheHit = usage.prompt_cache_hit_tokens ?: 0
                            val cacheMiss = usage.prompt_cache_miss_tokens ?: 0
                            if (cacheHit > 0) {
                                android.util.Log.d("DeepSeek", "Cache hit: $cacheHit tokens, Cache miss: $cacheMiss tokens")
                            }
                        }
                    } else {
                        _error.value = "No se recibió respuesta de DeepSeek"
                    }
                } else {
                    // Si las respuestas automáticas están desactivadas, solo mostrar el mensaje del usuario
                    android.util.Log.d("ChatViewModel", "Respuestas automáticas desactivadas, no se solicita respuesta de la IA")
                }
            } catch (e: HttpException) {
                // Manejar errores HTTP específicos
                val errorMessage = when (e.code()) {
                    401 -> "API key inválida. Verifica tu API key de DeepSeek."
                    402 -> "Saldo insuficiente. Por favor, recarga tu cuenta de DeepSeek en https://platform.deepseek.com"
                    429 -> "Demasiadas solicitudes. Por favor, espera un momento e intenta de nuevo."
                    500, 502, 503 -> "Error del servidor de DeepSeek. Por favor, intenta más tarde."
                    else -> "Error HTTP ${e.code()}: ${e.message()}"
                }
                _error.value = errorMessage
                android.util.Log.e("DeepSeek", "HTTP Error ${e.code()}: ${e.message()}")
            } catch (e: IOException) {
                _error.value = "Error de conexión: ${e.message}"
            } catch (e: Exception) {
                _error.value = "Error: ${e.message}"
                android.util.Log.e("DeepSeek", "Error inesperado", e)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun openDetailScreen(message: Message) {
        if (!message.isUser && message.originalUserMessage != null) {
            _selectedMessage.value = message
            val parts = splitTextIntoParts(message.text)
            _detailParts.value = parts
            _detailExplanations.value = emptyMap()
            _detailLoadingStates.value = emptyMap()
            _isLoadingDetail.value = true
            
            // Solicitar explicaciones para cada parte
            // Para mensajes de la IA, no añadir verificación (wasTranslated = true para evitar verificación)
            parts.forEachIndexed { index, (partText, _) ->
                requestDetailedExplanationForPart(partText, "part_$index", wasTranslated = true)
            }
        }
    }
    
    fun requestDetailExplanation(messageIndex: Int, sentenceIndex: Int, partIndex: Int, partText: String) {
        val key = getDetailKey(messageIndex, sentenceIndex, partIndex)
        
        // Si ya existe la explicación, solo toggle la visibilidad
        if (_detailExplanations.value.containsKey(key)) {
            toggleDetailVisibility(messageIndex, sentenceIndex, partIndex)
            return
        }
        
        // Verificar si el mensaje fue traducido del español
        // Solo añadir verificación si es un mensaje del usuario que no fue traducido
        val messages = _messages.value
        val wasTranslated = if (messageIndex < messages.size) {
            val message = messages[messageIndex]
            // Si es mensaje de la IA, no añadir verificación (wasTranslated = true)
            // Si es mensaje del usuario, verificar si fue traducido
            if (!message.isUser) {
                true // Mensaje de IA, no verificar
            } else {
                message.translatedText != null // Mensaje de usuario, verificar si fue traducido
            }
        } else {
            false
        }
        
        // Si no existe, solicitar la explicación
        _detailLoadingStates.value = _detailLoadingStates.value + (key to true)
        requestDetailedExplanationForPart(partText, key, wasTranslated)
    }

    fun closeDetailScreen() {
        _selectedMessage.value = null
        _detailExplanations.value = emptyMap()
        _detailLoadingStates.value = emptyMap()
        _detailVisibility.value = emptyMap()
        _detailParts.value = emptyList()
        _isLoadingDetail.value = false
    }
    
    /**
     * Genera la clave única para una parte específica
     */
    private fun getDetailKey(messageIndex: Int, sentenceIndex: Int, partIndex: Int): String {
        return "${messageIndex}_${sentenceIndex}_${partIndex}"
    }
    
    /**
     * Toggle la visibilidad de la explicación detallada de una parte
     */
    fun toggleDetailVisibility(messageIndex: Int, sentenceIndex: Int, partIndex: Int) {
        val key = getDetailKey(messageIndex, sentenceIndex, partIndex)
        val currentVisibility = _detailVisibility.value[key] ?: false
        _detailVisibility.value = _detailVisibility.value + (key to !currentVisibility)
    }
    
    /**
     * Divide un texto en partes según separadores (misma lógica que SentenceBubble)
     */
    private fun splitTextIntoParts(text: String): List<Pair<String, String>> {
        val trimmedText = text.trim()
        val separatorPattern = Regex("(\\.\\.\\.|。。。|[,，;；。!！?？~～])")
        
        if (trimmedText.length > 15 && separatorPattern.containsMatchIn(trimmedText)) {
            val matches = separatorPattern.findAll(trimmedText)
            val partsList = mutableListOf<Pair<String, String>>() // (texto, separador)
            var lastIndex = 0
            
            matches.forEach { match ->
                val partText = trimmedText.substring(lastIndex, match.range.first).trim()
                val separator = match.value
                
                if (partText.isNotEmpty()) {
                    partsList.add(Pair(partText, separator))
                }
                lastIndex = match.range.last + 1
            }
            
            // Agregar el texto restante después del último separador
            if (lastIndex < trimmedText.length) {
                val remainingText = trimmedText.substring(lastIndex).trim()
                if (remainingText.isNotEmpty()) {
                    partsList.add(Pair(remainingText, ""))
                }
            }
            
            // Si no se encontraron partes válidas, devolver la frase completa
            return if (partsList.isEmpty()) {
                listOf(Pair(trimmedText, ""))
            } else {
                partsList
            }
        } else {
            return listOf(Pair(trimmedText, ""))
        }
    }
    
    /**
     * Construye el prompt completo de explicación con el texto específico
     * @param chineseText Texto en chino a explicar
     * @param wasTranslated Si el texto fue traducido del español (true) o escrito directamente en chino (false)
     */
    private fun buildExplanationPrompt(chineseText: String, wasTranslated: Boolean = false): String {
        val basePrompt = EXPLANATION_PROMPT_TEMPLATE.format(chineseText)
        return if (!wasTranslated) {
            // Si no fue traducido, añadir instrucción de verificación
            basePrompt + VERIFICATION_INSTRUCTION
        } else {
            basePrompt
        }
    }
    
    /**
     * Solicita explicación para una frase específica
     * Usa caché si la explicación ya fue solicitada anteriormente
     * Permite reintentos si hubo un error previo
     */
    fun requestSentenceExplanation(messageIndex: Int, sentenceIndex: Int) {
        val messages = _messages.value
        if (messageIndex >= messages.size) return
        
        val message = messages[messageIndex]
        if (sentenceIndex >= message.sentences.size) return
        
        val sentence = message.sentences[sentenceIndex]
        val sentenceText = sentence.text
        
        // Verificar si el mensaje fue traducido del español
        // Si translatedText != null, significa que fue traducido
        val wasTranslated = message.translatedText != null
        
        // Verificar caché
        if (explanationCache.containsKey(sentenceText)) {
            // Actualizar la frase con la explicación del caché
            updateSentenceExplanation(messageIndex, sentenceIndex, explanationCache[sentenceText]!!)
            // Mostrar la explicación automáticamente si está cacheada
            toggleExplanationVisibility(messageIndex, sentenceIndex, true)
            return
        }
        
        // Limpiar error previo si existe
        clearSentenceError(messageIndex, sentenceIndex)
        
        // Marcar como cargando
        updateSentenceLoadingState(messageIndex, sentenceIndex, true)
        
        viewModelScope.launch {
            try {
                android.util.Log.d("DeepSeek", "Solicitando explicación para: $sentenceText (traducido: $wasTranslated)")
                val explanationPrompt = buildExplanationPrompt(sentenceText, wasTranslated)

                val response = apiService.sendMessage(
                    authorization = "Bearer ${ApiConfig.DEEPSEEK_API_KEY}",
                    request = com.example.mandarinchat.api.DeepSeekRequest(
                        model = "deepseek-chat",
                        messages = listOf(
                            ApiChatMessage(
                                role = "system",
                                content = EXPLANATION_SYSTEM_PROMPT
                            ),
                            ApiChatMessage(
                                role = "user",
                                content = explanationPrompt
                            )
                        ),
                        temperature = 0.7
                    )
                )
                
                android.util.Log.d("DeepSeek", "Respuesta recibida. Choices: ${response.choices.size}")
                if (response.choices.isNotEmpty()) {
                    val choice = response.choices[0]
                    val content = choice.message.content
                    val finishReason = choice.finish_reason
                    android.util.Log.d("DeepSeek", "Finish reason: $finishReason")
                    android.util.Log.d("DeepSeek", "Contenido recibido (longitud: ${content.length}): ${content.take(200)}...")
                    
                    val explanation = content.trim()
                    
                    // Verificar que la explicación no esté vacía
                    if (explanation.isNotEmpty()) {
                        // Guardar en caché
                        explanationCache[sentenceText] = explanation
                        // Actualizar la frase y mostrar automáticamente
                        updateSentenceExplanation(messageIndex, sentenceIndex, explanation)
                        toggleExplanationVisibility(messageIndex, sentenceIndex, true)
                        android.util.Log.d("DeepSeek", "Explicación guardada exitosamente para: $sentenceText")
                    } else {
                        android.util.Log.e("DeepSeek", "Explicación vacía recibida para: $sentenceText. Finish reason: $finishReason")
                        val errorMsg = when (finishReason) {
                            "length" -> "La explicación fue truncada. Intenta con una frase más corta."
                            "stop" -> "La explicación recibida está vacía. Intenta de nuevo."
                            else -> "La explicación recibida está vacía (finish_reason: $finishReason). Intenta de nuevo."
                        }
                        setSentenceError(messageIndex, sentenceIndex, errorMsg)
                    }
                } else {
                    android.util.Log.e("DeepSeek", "No hay choices en la respuesta")
                    setSentenceError(messageIndex, sentenceIndex, "No se pudo obtener la explicación")
                }
            } catch (e: java.net.SocketTimeoutException) {
                setSentenceError(messageIndex, sentenceIndex, "Timeout: La petición tardó demasiado. Puedes intentar de nuevo.")
            } catch (e: java.net.UnknownHostException) {
                setSentenceError(messageIndex, sentenceIndex, "Error de conexión: No se pudo conectar al servidor.")
            } catch (e: IOException) {
                setSentenceError(messageIndex, sentenceIndex, "Error de conexión: ${e.message ?: "Error desconocido"}. Puedes intentar de nuevo.")
            } catch (e: HttpException) {
                val errorMessage = when (e.code()) {
                    401 -> "API key inválida."
                    402 -> "Saldo insuficiente."
                    429 -> "Demasiadas solicitudes. Intenta más tarde."
                    500, 502, 503 -> "Error del servidor. Puedes intentar de nuevo."
                    else -> "Error HTTP ${e.code()}"
                }
                setSentenceError(messageIndex, sentenceIndex, errorMessage)
            } catch (e: Exception) {
                setSentenceError(messageIndex, sentenceIndex, "Error: ${e.message ?: "Error desconocido"}. Puedes intentar de nuevo.")
            } finally {
                updateSentenceLoadingState(messageIndex, sentenceIndex, false)
            }
        }
    }
    
    private fun updateSentenceExplanation(messageIndex: Int, sentenceIndex: Int, explanation: String) {
        // Usar una copia nueva de la lista para evitar problemas de concurrencia
        val currentMessages = _messages.value
        val messages = currentMessages.toMutableList()
        android.util.Log.d("DeepSeek", "updateSentenceExplanation: messageIndex=$messageIndex, sentenceIndex=$sentenceIndex, messages.size=${messages.size}")
        
        if (messageIndex >= messages.size) {
            android.util.Log.e("DeepSeek", "messageIndex $messageIndex fuera de rango (size=${messages.size})")
            return
        }
        
        val message = messages[messageIndex]
        android.util.Log.d("DeepSeek", "Mensaje encontrado: isUser=${message.isUser}, text=${message.text.take(30)}, sentences.size=${message.sentences.size}, translatedText=${message.translatedText?.take(30)}")
        
        if (message.sentences.isEmpty()) {
            android.util.Log.e("DeepSeek", "El mensaje no tiene frases")
            return
        }
        
        val sentences = message.sentences.toMutableList()
        if (sentenceIndex >= sentences.size) {
            android.util.Log.e("DeepSeek", "sentenceIndex $sentenceIndex fuera de rango (size=${sentences.size})")
            return
        }
        
        val oldSentence = sentences[sentenceIndex]
        android.util.Log.d("DeepSeek", "Frase antes: text=${oldSentence.text.take(30)}, explanation=${oldSentence.explanation?.take(50)}, visible=${oldSentence.isExplanationVisible}")
        
        sentences[sentenceIndex] = oldSentence.copy(
            explanation = explanation,
            explanationError = null // Limpiar error si hay explicación
        )
        
        val newSentence = sentences[sentenceIndex]
        android.util.Log.d("DeepSeek", "Frase después: explanation=${newSentence.explanation?.take(50)}, visible=${newSentence.isExplanationVisible}")
        
        // Crear una nueva lista completamente nueva para asegurar que Compose detecte el cambio
        val updatedMessage = message.copy(sentences = sentences)
        val newMessagesList = messages.toMutableList().apply {
            this[messageIndex] = updatedMessage
        }
        _messages.value = newMessagesList
        
        // Verificar que se actualizó correctamente
        val verificationMessage = _messages.value[messageIndex]
        val verificationSentence = verificationMessage.sentences[sentenceIndex]
        android.util.Log.d("DeepSeek", "Verificación: explanation=${verificationSentence.explanation?.take(50)}, visible=${verificationSentence.isExplanationVisible}")
    }
    
    private fun updateSentenceLoadingState(messageIndex: Int, sentenceIndex: Int, isLoading: Boolean) {
        val messages = _messages.value.toMutableList()
        if (messageIndex < messages.size) {
            val message = messages[messageIndex]
            val sentences = message.sentences.toMutableList()
            if (sentenceIndex < sentences.size) {
                sentences[sentenceIndex] = sentences[sentenceIndex].copy(isLoadingExplanation = isLoading)
                messages[messageIndex] = message.copy(sentences = sentences)
                _messages.value = messages
            }
        }
    }
    
    private fun setSentenceError(messageIndex: Int, sentenceIndex: Int, error: String) {
        val messages = _messages.value.toMutableList()
        if (messageIndex < messages.size) {
            val message = messages[messageIndex]
            val sentences = message.sentences.toMutableList()
            if (sentenceIndex < sentences.size) {
                sentences[sentenceIndex] = sentences[sentenceIndex].copy(
                    explanationError = error,
                    explanation = null // Limpiar explicación si hay error
                )
                messages[messageIndex] = message.copy(sentences = sentences)
                _messages.value = messages
            }
        }
    }
    
    private fun clearSentenceError(messageIndex: Int, sentenceIndex: Int) {
        val messages = _messages.value.toMutableList()
        if (messageIndex < messages.size) {
            val message = messages[messageIndex]
            val sentences = message.sentences.toMutableList()
            if (sentenceIndex < sentences.size) {
                sentences[sentenceIndex] = sentences[sentenceIndex].copy(explanationError = null)
                messages[messageIndex] = message.copy(sentences = sentences)
                _messages.value = messages
            }
        }
    }
    
    fun toggleExplanationVisibility(messageIndex: Int, sentenceIndex: Int, visible: Boolean? = null) {
        val currentMessages = _messages.value
        val messages = currentMessages.toMutableList()
        android.util.Log.d("DeepSeek", "toggleExplanationVisibility: messageIndex=$messageIndex, sentenceIndex=$sentenceIndex, visible=$visible")
        
        if (messageIndex >= messages.size) {
            android.util.Log.e("DeepSeek", "messageIndex $messageIndex fuera de rango en toggleExplanationVisibility")
            return
        }
        
        val message = messages[messageIndex]
        val sentences = message.sentences.toMutableList()
        
        if (sentenceIndex >= sentences.size) {
            android.util.Log.e("DeepSeek", "sentenceIndex $sentenceIndex fuera de rango en toggleExplanationVisibility")
            return
        }
        
        val currentVisibility = sentences[sentenceIndex].isExplanationVisible
        val newVisibility = visible ?: !currentVisibility
        android.util.Log.d("DeepSeek", "Cambiando visibilidad de $currentVisibility a $newVisibility")
        
        sentences[sentenceIndex] = sentences[sentenceIndex].copy(
            isExplanationVisible = newVisibility
        )
        
        // Crear una nueva lista completamente nueva para asegurar que Compose detecte el cambio
        val updatedMessage = message.copy(sentences = sentences)
        val newMessagesList = messages.toMutableList().apply {
            this[messageIndex] = updatedMessage
        }
        _messages.value = newMessagesList
        
        // Verificar que se actualizó correctamente
        val verificationMessage = _messages.value[messageIndex]
        val verificationSentence = verificationMessage.sentences[sentenceIndex]
        android.util.Log.d("DeepSeek", "Visibilidad actualizada. Nueva visibilidad: ${verificationSentence.isExplanationVisible}")
    }

    private fun requestDetailedExplanationForPart(partText: String, key: String, wasTranslated: Boolean = false) {
        viewModelScope.launch {
            try {
                val explanationPrompt = buildExplanationPrompt(partText, wasTranslated)

                val response = apiService.sendMessage(
                    authorization = "Bearer ${ApiConfig.DEEPSEEK_API_KEY}",
                    request = com.example.mandarinchat.api.DeepSeekRequest(
                        model = "deepseek-chat",
                        messages = listOf(
                            ApiChatMessage(
                                role = "system",
                                content = EXPLANATION_SYSTEM_PROMPT
                            ),
                            ApiChatMessage(
                                role = "user",
                                content = explanationPrompt
                            )
                        ),
                        temperature = 0.7
                    )
                )

                val explanation = if (response.choices.isNotEmpty()) {
                    response.choices[0].message.content
                } else {
                    "No se pudo obtener la explicación"
                }
                
                // Actualizar el mapa de explicaciones y mostrar automáticamente
                _detailExplanations.value = _detailExplanations.value + (key to explanation)
                // Solo actualizar visibilidad si no es para DetailScreen (Dialog)
                if (!key.startsWith("part_")) {
                    _detailVisibility.value = _detailVisibility.value + (key to true)
                }
                
                // Actualizar isLoadingDetail si es para DetailScreen
                if (key.startsWith("part_")) {
                    val allPartsLoaded = _detailParts.value.size == _detailExplanations.value.filterKeys { it.startsWith("part_") }.size
                    if (allPartsLoaded) {
                        _isLoadingDetail.value = false
                    }
                }
            } catch (e: HttpException) {
                // Manejar errores HTTP específicos
                val errorMessage = when (e.code()) {
                    401 -> "API key inválida. Verifica tu API key de DeepSeek."
                    402 -> "Saldo insuficiente. Por favor, recarga tu cuenta de DeepSeek."
                    429 -> "Demasiadas solicitudes. Por favor, espera un momento."
                    500, 502, 503 -> "Error del servidor. Intenta más tarde."
                    else -> "Error HTTP ${e.code()}"
                }
                _detailExplanations.value = _detailExplanations.value + (key to errorMessage)
            } catch (e: IOException) {
                _detailExplanations.value = _detailExplanations.value + (key to "Error de conexión: ${e.message}")
            } catch (e: Exception) {
                _detailExplanations.value = _detailExplanations.value + (key to "Error: ${e.message}")
            } finally {
                _detailLoadingStates.value = _detailLoadingStates.value + (key to false)
            }
        }
    }

    fun clearChat() {
        _messages.value = emptyList()
        _error.value = null
    }

    fun clearError() {
        _error.value = null
    }
}

