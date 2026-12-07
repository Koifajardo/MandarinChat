package com.example.mandarinchat.ui.sentence

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandarinchat.api.ApiConfig
import com.example.mandarinchat.api.ChatMessage
import com.example.mandarinchat.api.DeepSeekRequest
import com.example.mandarinchat.api.ApiClient
import com.example.mandarinchat.utils.PinyinUtils
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

data class SentenceJson(
    val chinese: String,
    val meaning: String
)

enum class HSKLevel(val displayName: String, val description: String) {
    HSK1("HSK 1", "Nivel básico - 150 palabras"),
    HSK2("HSK 2", "Nivel básico - 300 palabras"),
    HSK3("HSK 3", "Nivel intermedio - 600 palabras"),
    HSK4("HSK 4", "Nivel intermedio - 1200 palabras"),
    HSK5("HSK 5", "Nivel avanzado - 2500 palabras")
}

data class GeneratedSentence(
    val chinese: String,
    val pinyin: String,
    val meaning: String
)

class SentencePracticeViewModel : ViewModel() {
    private val apiService = ApiClient.deepSeekApiService
    
    private val _selectedLevel = MutableStateFlow<HSKLevel?>(null)
    val selectedLevel: StateFlow<HSKLevel?> = _selectedLevel.asStateFlow()
    
    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()
    
    private val _currentSentence = MutableStateFlow<GeneratedSentence?>(null)
    val currentSentence: StateFlow<GeneratedSentence?> = _currentSentence.asStateFlow()
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()
    
    private val _showText = MutableStateFlow(false)
    val showText: StateFlow<Boolean> = _showText.asStateFlow()
    
    private val _explanation = MutableStateFlow<String?>(null)
    val explanation: StateFlow<String?> = _explanation.asStateFlow()
    
    private val _isLoadingExplanation = MutableStateFlow(false)
    val isLoadingExplanation: StateFlow<Boolean> = _isLoadingExplanation.asStateFlow()
    
    private val _showExplanation = MutableStateFlow(false)
    val showExplanation: StateFlow<Boolean> = _showExplanation.asStateFlow()
    
    fun selectLevel(level: HSKLevel) {
        _selectedLevel.value = level
        _currentSentence.value = null
        _showText.value = false
        _errorMessage.value = null
        // Resetear explicación al cambiar de nivel
        _explanation.value = null
        _showExplanation.value = false
    }
    
    fun generateSentence(context: Context) {
        val level = _selectedLevel.value
        if (level == null) {
            _errorMessage.value = "Por favor, selecciona un nivel HSK primero"
            return
        }
        
        viewModelScope.launch {
            _isGenerating.value = true
            _errorMessage.value = null
            _showText.value = false
            // Resetear explicación cuando se genera una nueva frase
            _explanation.value = null
            _showExplanation.value = false
            
            try {
                val systemPrompt = """Eres un experto en enseñanza de chino mandarín. 
                Genera una frase en chino mandarín apropiada para el nivel ${level.displayName}.
                La frase debe ser natural, útil y práctica para estudiantes de ese nivel.
                
                Responde ÚNICAMENTE en formato JSON, sin texto adicional:
                {
                    "chinese": "la frase en caracteres chinos",
                    "meaning": "la traducción al español"
                }
                
                IMPORTANTE:
                - La frase debe ser apropiada para ${level.displayName}
                - Debe ser una frase completa y natural
                - La traducción debe ser clara y precisa
                - SIEMPRE genera una frase DIFERENTE a las anteriores
                - Varía los temas, situaciones y vocabulario en cada frase
                - No repitas frases similares"""
                
                // Añadir variabilidad al prompt para generar frases diferentes
                val topics = listOf(
                    "una situación cotidiana",
                    "una conversación entre amigos",
                    "una pregunta sobre el tiempo",
                    "una descripción de actividades",
                    "una expresión de sentimientos",
                    "una pregunta sobre direcciones",
                    "una conversación en una tienda",
                    "una descripción de comida",
                    "una expresión de preferencias",
                    "una pregunta sobre la familia",
                    "una conversación sobre estudios",
                    "una descripción del clima",
                    "una expresión de tiempo",
                    "una pregunta sobre hobbies",
                    "una conversación sobre viajes"
                )
                val randomTopic = topics.random()
                
                val userPrompt = "Genera una frase en chino para ${level.displayName} sobre $randomTopic. Asegúrate de que sea diferente a cualquier frase que hayas generado antes."
                
                val request = DeepSeekRequest(
                    model = "deepseek-chat",
                    messages = listOf(
                        ChatMessage(role = "system", content = systemPrompt),
                        ChatMessage(role = "user", content = userPrompt)
                    ),
                    temperature = 1.0 // Aumentar temperatura para más variabilidad
                )
                
                val response = apiService.sendMessage("Bearer ${ApiConfig.DEEPSEEK_API_KEY}", request)
                val aiResponse = response.choices.firstOrNull()?.message?.content ?: ""
                Log.d("SentencePracticeViewModel", "Respuesta IA: $aiResponse")
                
                // Extraer JSON de la respuesta, eliminando markdown si existe
                val cleanedResponse = aiResponse.replace("```json", "").replace("```", "").trim()
                val jsonStartIndex = cleanedResponse.indexOf('{')
                val jsonEndIndex = cleanedResponse.lastIndexOf('}')
                
                val jsonString = if (jsonStartIndex != -1 && jsonEndIndex != -1 && jsonEndIndex > jsonStartIndex) {
                    cleanedResponse.substring(jsonStartIndex, jsonEndIndex + 1)
                } else {
                    ""
                }
                
                if (jsonString.isBlank()) {
                    _errorMessage.value = "La IA no pudo generar una frase válida."
                    return@launch
                }
                
                // Parsear JSON usando Gson
                val sentenceJson = try {
                    Gson().fromJson(jsonString, SentenceJson::class.java)
                } catch (e: Exception) {
                    Log.e("SentencePracticeViewModel", "Error al parsear JSON: ${e.message}", e)
                    _errorMessage.value = "Error al procesar la respuesta de la IA."
                    return@launch
                }
                
                if (sentenceJson == null || sentenceJson.chinese.isBlank()) {
                    _errorMessage.value = "La IA no pudo generar una frase válida."
                    return@launch
                }
                
                val chinese = sentenceJson.chinese
                val meaning = sentenceJson.meaning
                
                // Generar pinyin usando PinyinUtils
                val pinyinPairs = PinyinUtils.chineseToPinyinGrouped(chinese)
                val pinyin = pinyinPairs.joinToString(" ") { it.second }
                
                _currentSentence.value = GeneratedSentence(
                    chinese = chinese,
                    pinyin = pinyin,
                    meaning = meaning
                )
                
            } catch (e: HttpException) {
                Log.e("SentencePracticeViewModel", "Error HTTP al generar frase: ${e.code()} - ${e.message()}", e)
                _errorMessage.value = "Error de red al generar frase: ${e.message}"
            } catch (e: IOException) {
                Log.e("SentencePracticeViewModel", "Error de conexión al generar frase: ${e.message}", e)
                _errorMessage.value = "Error de conexión al generar frase: ${e.message}"
            } catch (e: Exception) {
                Log.e("SentencePracticeViewModel", "Error al generar frase: ${e.message}", e)
                _errorMessage.value = "Error al generar la frase: ${e.message}"
            } finally {
                _isGenerating.value = false
            }
        }
    }
    
    fun toggleShowText() {
        _showText.value = !_showText.value
    }
    
    fun hideText() {
        _showText.value = false
    }
    
    fun requestExplanation() {
        val sentence = _currentSentence.value
        if (sentence == null) return
        
        // Si ya existe la explicación, solo toggle la visibilidad
        if (_explanation.value != null) {
            _showExplanation.value = !_showExplanation.value
            return
        }
        
        viewModelScope.launch {
            _isLoadingExplanation.value = true
            _errorMessage.value = null
            
            try {
                val systemPrompt = """Eres un experto en enseñanza de chino mandarín. Explicas textos en chino en español, incluyendo siempre el pinyin (pronunciación) de las palabras en el desglose. El pinyin siempre debe ir en negrita.
                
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
                - Después de una coma haz SIEMPRE un salto de línea"""
                
                val userPrompt = "Explica esta frase en chino: ${sentence.chinese}"
                
                val request = DeepSeekRequest(
                    model = "deepseek-chat",
                    messages = listOf(
                        ChatMessage(role = "system", content = systemPrompt),
                        ChatMessage(role = "user", content = userPrompt)
                    ),
                    temperature = 0.7
                )
                
                val response = apiService.sendMessage("Bearer ${ApiConfig.DEEPSEEK_API_KEY}", request)
                val explanationText = response.choices.firstOrNull()?.message?.content ?: ""
                
                _explanation.value = explanationText
                _showExplanation.value = true
                
            } catch (e: HttpException) {
                Log.e("SentencePracticeViewModel", "Error HTTP al obtener explicación: ${e.code()} - ${e.message()}", e)
                _errorMessage.value = "Error de red al obtener explicación: ${e.message}"
            } catch (e: IOException) {
                Log.e("SentencePracticeViewModel", "Error de conexión al obtener explicación: ${e.message}", e)
                _errorMessage.value = "Error de conexión al obtener explicación: ${e.message}"
            } catch (e: Exception) {
                Log.e("SentencePracticeViewModel", "Error al obtener explicación: ${e.message}", e)
                _errorMessage.value = "Error al obtener la explicación: ${e.message}"
            } finally {
                _isLoadingExplanation.value = false
            }
        }
    }
    
    fun toggleExplanationVisibility() {
        _showExplanation.value = !_showExplanation.value
    }
}
