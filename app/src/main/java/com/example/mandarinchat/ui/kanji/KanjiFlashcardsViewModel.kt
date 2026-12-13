package com.example.mandarinchat.ui.kanji

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandarinchat.api.ApiClient
import com.example.mandarinchat.api.ApiConfig
import com.example.mandarinchat.api.ChatMessage
import com.example.mandarinchat.api.DeepSeekRequest
import com.example.mandarinchat.data.KanjiCard
import com.example.mandarinchat.data.CardReviewResult
import com.example.mandarinchat.utils.HskDataLoader
import com.example.mandarinchat.utils.PinyinUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.io.IOException

data class GeneratedSentence(val chinese: String, val pinyin: String, val meaning: String)
data class SessionSentencePayload(val sentence: GeneratedSentence, val seq: Int)
data class SessionPreloaded(val sentence: GeneratedSentence, val explanation: String?)

class KanjiFlashcardsViewModel : ViewModel() {

    companion object {
        const val SESSION_DURATION_MS = 300_000L
        const val WORD_DISPLAY_MS = 6_000L
        const val SESSION_SENTENCE_TIMEOUT_MS = 20_000L
        const val PRELOAD_LOOKAHEAD = 3
    }

    private var appContext: Context? = null

    private val _cards = MutableStateFlow<List<KanjiCard>>(emptyList())
    val cards: StateFlow<List<KanjiCard>> = _cards.asStateFlow()

    // Palabras que se practican: HSK seleccionados + "Mis palabras" si está activado.
    // Tarjetas normales y quiz usan este grupo.
    private val _practiceCards = MutableStateFlow<List<KanjiCard>>(emptyList())
    val practiceCards: StateFlow<List<KanjiCard>> = _practiceCards.asStateFlow()

    private val _currentCardIndex = MutableStateFlow(0)
    val currentCardIndex: StateFlow<Int> = _currentCardIndex.asStateFlow()

    private val _isFlipped = MutableStateFlow(false)
    val isFlipped: StateFlow<Boolean> = _isFlipped.asStateFlow()

    private val _showAddDialog = MutableStateFlow(false)
    val showAddDialog: StateFlow<Boolean> = _showAddDialog.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    private val _isGeneratingWithAI = MutableStateFlow(false)
    val isGeneratingWithAI: StateFlow<Boolean> = _isGeneratingWithAI.asStateFlow()

    private val _isQuizMode = MutableStateFlow(false)
    val isQuizMode: StateFlow<Boolean> = _isQuizMode.asStateFlow()

    private val _quizCards = MutableStateFlow<List<KanjiCard>>(emptyList())
    val quizCards: StateFlow<List<KanjiCard>> = _quizCards.asStateFlow()

    private val _quizCardCount = MutableStateFlow(20)
    val quizCardCount: StateFlow<Int> = _quizCardCount.asStateFlow()

    private val _showQuizCountDialog = MutableStateFlow(false)
    val showQuizCountDialog: StateFlow<Boolean> = _showQuizCountDialog.asStateFlow()

    private val _quizOptions = MutableStateFlow<List<String>>(emptyList())
    val quizOptions: StateFlow<List<String>> = _quizOptions.asStateFlow()

    private val _correctAnswerIndex = MutableStateFlow(-1)
    val correctAnswerIndex: StateFlow<Int> = _correctAnswerIndex.asStateFlow()

    private val _selectedAnswerIndex = MutableStateFlow<Int?>(null)
    val selectedAnswerIndex: StateFlow<Int?> = _selectedAnswerIndex.asStateFlow()

    private val _isAnswerCorrect = MutableStateFlow<Boolean?>(null)
    val isAnswerCorrect: StateFlow<Boolean?> = _isAnswerCorrect.asStateFlow()

    private val _isReviewingWithAI = MutableStateFlow(false)
    val isReviewingWithAI: StateFlow<Boolean> = _isReviewingWithAI.asStateFlow()

    private val _reviewResults = MutableStateFlow<List<CardReviewResult>>(emptyList())
    val reviewResults: StateFlow<List<CardReviewResult>> = _reviewResults.asStateFlow()

    private val _showReviewDialog = MutableStateFlow(false)
    val showReviewDialog: StateFlow<Boolean> = _showReviewDialog.asStateFlow()

    private val _selectedHskLevels = MutableStateFlow<Set<Int>>(emptySet())
    val selectedHskLevels: StateFlow<Set<Int>> = _selectedHskLevels.asStateFlow()

    private val _includeUserWords = MutableStateFlow(false)
    val includeUserWords: StateFlow<Boolean> = _includeUserWords.asStateFlow()

    private val _hskWordCounts = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val hskWordCounts: StateFlow<Map<Int, Int>> = _hskWordCounts.asStateFlow()

    private val _showHskSelectionDialog = MutableStateFlow(false)
    val showHskSelectionDialog: StateFlow<Boolean> = _showHskSelectionDialog.asStateFlow()

    private val _isSessionActive = MutableStateFlow(false)
    val isSessionActive: StateFlow<Boolean> = _isSessionActive.asStateFlow()

    private val _sessionTimeRemaining = MutableStateFlow(SESSION_DURATION_MS)
    val sessionTimeRemaining: StateFlow<Long> = _sessionTimeRemaining.asStateFlow()

    private val _sessionDurationMs = MutableStateFlow(SESSION_DURATION_MS)
    val sessionDurationMs: StateFlow<Long> = _sessionDurationMs.asStateFlow()

    private val _sessionMode = MutableStateFlow<SessionMode>(SessionMode.REVIEW)
    val sessionMode: StateFlow<SessionMode> = _sessionMode.asStateFlow()

    private val _sessionWords = MutableStateFlow<List<KanjiCard>>(emptyList())
    val sessionWords: StateFlow<List<KanjiCard>> = _sessionWords.asStateFlow()

    private val _sessionWordIndex = MutableStateFlow(0)
    val sessionWordIndex: StateFlow<Int> = _sessionWordIndex.asStateFlow()

    private val _pendingTtsText = MutableStateFlow<String?>(null)
    val pendingTtsText: StateFlow<String?> = _pendingTtsText.asStateFlow()

    private val _showSessionResult = MutableStateFlow(false)
    val showSessionResult: StateFlow<Boolean> = _showSessionResult.asStateFlow()

    private val _sessionReviewedCount = MutableStateFlow(0)
    val sessionReviewedCount: StateFlow<Int> = _sessionReviewedCount.asStateFlow()

    private val _sessionNewWordsCount = MutableStateFlow(0)
    val sessionNewWordsCount: StateFlow<Int> = _sessionNewWordsCount.asStateFlow()

    private val _learnedWords = MutableStateFlow<List<KanjiCard>>(emptyList())
    val learnedWords: StateFlow<List<KanjiCard>> = _learnedWords.asStateFlow()

    private val _selectedLearnedWord = MutableStateFlow<KanjiCard?>(null)
    val selectedLearnedWord: StateFlow<KanjiCard?> = _selectedLearnedWord.asStateFlow()

    private val _isGeneratingSentence = MutableStateFlow(false)
    val isGeneratingSentence: StateFlow<Boolean> = _isGeneratingSentence.asStateFlow()

    private val _generatedSentence = MutableStateFlow<GeneratedSentence?>(null)
    val generatedSentence: StateFlow<GeneratedSentence?> = _generatedSentence.asStateFlow()

    private val _showSentenceText = MutableStateFlow(false)
    val showSentenceText: StateFlow<Boolean> = _showSentenceText.asStateFlow()

    private val _sentenceExplanation = MutableStateFlow<String?>(null)
    val sentenceExplanation: StateFlow<String?> = _sentenceExplanation.asStateFlow()

    private val _isLoadingExplanation = MutableStateFlow(false)
    val isLoadingExplanation: StateFlow<Boolean> = _isLoadingExplanation.asStateFlow()

    private val _showSentenceExplanation = MutableStateFlow(false)
    val showSentenceExplanation: StateFlow<Boolean> = _showSentenceExplanation.asStateFlow()

    private val _sessionSentence = MutableStateFlow<SessionSentencePayload?>(null)
    val sessionSentence: StateFlow<SessionSentencePayload?> = _sessionSentence.asStateFlow()

    private val _isLoadingSessionSentence = MutableStateFlow(false)
    val isLoadingSessionSentence: StateFlow<Boolean> = _isLoadingSessionSentence.asStateFlow()

    private val _sessionSentenceExplanation = MutableStateFlow<String?>(null)
    val sessionSentenceExplanation: StateFlow<String?> = _sessionSentenceExplanation.asStateFlow()

    private val _sessionSentenceSpeechDone = MutableStateFlow(false)
    val sessionSentenceSpeechDone: StateFlow<Boolean> = _sessionSentenceSpeechDone.asStateFlow()

    private val _sessionWordSpeechDone = MutableStateFlow(false)
    val sessionWordSpeechDone: StateFlow<Boolean> = _sessionWordSpeechDone.asStateFlow()

    private val _sessionShowSentence = MutableStateFlow(true)
    val sessionShowSentence: StateFlow<Boolean> = _sessionShowSentence.asStateFlow()

    private val _sessionWordDurationMs = MutableStateFlow(12_000L)
    val sessionWordDurationMs: StateFlow<Long> = _sessionWordDurationMs.asStateFlow()

    private val _reviewWordCount = MutableStateFlow(50)
    val reviewWordCount: StateFlow<Int> = _reviewWordCount.asStateFlow()

    private val _newWordsCount = MutableStateFlow(10)
    val newWordsCount: StateFlow<Int> = _newWordsCount.asStateFlow()

    private val _preloadedSentences = MutableStateFlow<Map<String, SessionPreloaded>>(emptyMap())
    val preloadedSentences: StateFlow<Map<String, SessionPreloaded>> = _preloadedSentences.asStateFlow()

    private var timerJob: Job? = null
    private var wordAdvanceJob: Job? = null
    private var preloadJob: Job? = null
    private var sessionSentenceSeq = 0

    private val apiService = ApiClient.deepSeekApiService

    private val PREFS_NAME = "kanji_flashcards_prefs"
    private val KEY_CARDS = "kanji_cards"
    private val KEY_HSK_SELECTION = "hsk_selected_levels"
    private val KEY_INCLUDE_USER = "hsk_include_user"
    private val KEY_SHOW_SENTENCE = "session_show_sentence"
    private val KEY_WORD_DURATION = "session_word_duration"
    private val KEY_REVIEW_WORD_COUNT = "review_word_count"
    private val KEY_NEW_WORDS_COUNT = "new_words_count"

    enum class SessionMode {
        REVIEW,
        NEW_WORDS
    }

    fun loadCards(context: Context) {
        appContext = context.applicationContext
        viewModelScope.launch {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val cardsJson = prefs.getString(KEY_CARDS, null)

                if (cardsJson != null && cardsJson.isNotEmpty()) {
                    val type = object : TypeToken<List<KanjiCard>>() {}.type
                    val loadedCards = Gson().fromJson<List<KanjiCard>>(cardsJson, type)
                    _cards.value = loadedCards
                } else {
                    _cards.value = emptyList()
                }

                loadHskSelection(context)
                loadHskWordCounts(context)
                refreshPracticePool(context)
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al cargar tarjetas: ${e.message}", e)
                _errorMessage.value = "Error al cargar las tarjetas: ${e.message}"
            }
        }
    }

    private fun saveCards(context: Context) {
        viewModelScope.launch {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val cardsJson = Gson().toJson(_cards.value)
                prefs.edit().putString(KEY_CARDS, cardsJson).apply()
                refreshPracticePool(context)
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al guardar tarjetas: ${e.message}", e)
            }
        }
    }

    /** Recalcula el grupo de palabras practicadas y mantiene el índice dentro de rango. */
    private fun refreshPracticePool(context: Context) {
        val pool = getAvailableWords(context)
        _practiceCards.value = pool
        if (_currentCardIndex.value >= pool.size) {
            _currentCardIndex.value = 0
        }
        _isFlipped.value = false
    }

    private fun loadHskSelection(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val levelsJson = prefs.getString(KEY_HSK_SELECTION, null)
        if (levelsJson != null) {
            val type = object : TypeToken<Set<Int>>() {}.type
            val levels: Set<Int> = Gson().fromJson(levelsJson, type)
            _selectedHskLevels.value = levels
        }
        _includeUserWords.value = prefs.getBoolean(KEY_INCLUDE_USER, false)
        _sessionShowSentence.value = prefs.getBoolean(KEY_SHOW_SENTENCE, true)
        _sessionWordDurationMs.value = prefs.getLong(KEY_WORD_DURATION, 12_000L)
        _reviewWordCount.value = prefs.getInt(KEY_REVIEW_WORD_COUNT, 50)
        _newWordsCount.value = prefs.getInt(KEY_NEW_WORDS_COUNT, 10)
    }

    private fun saveHskSelection(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = Gson().toJson(_selectedHskLevels.value)
        prefs.edit()
            .putString(KEY_HSK_SELECTION, json)
            .putBoolean(KEY_INCLUDE_USER, _includeUserWords.value)
            .putBoolean(KEY_SHOW_SENTENCE, _sessionShowSentence.value)
            .putLong(KEY_WORD_DURATION, _sessionWordDurationMs.value)
            .putInt(KEY_REVIEW_WORD_COUNT, _reviewWordCount.value)
            .putInt(KEY_NEW_WORDS_COUNT, _newWordsCount.value)
            .apply()
    }

    fun setSessionShowSentence(show: Boolean) {
        _sessionShowSentence.value = show
        appContext?.let { saveHskSelection(it) }
    }

    fun setSessionWordDurationMs(ms: Long) {
        _sessionWordDurationMs.value = ms.coerceIn(6_000L, 60_000L)
        appContext?.let { saveHskSelection(it) }
    }

    fun setReviewWordCount(count: Int) {
        _reviewWordCount.value = count.coerceIn(10, 500)
        appContext?.let { saveHskSelection(it) }
    }

    fun setNewWordsCount(count: Int) {
        _newWordsCount.value = count.coerceIn(5, 50)
        appContext?.let { saveHskSelection(it) }
    }

    private fun loadHskWordCounts(context: Context) {
        val counts = mutableMapOf<Int, Int>()
        for (level in 1..6) {
            counts[level] = HskDataLoader.getLevelWordCount(context, level)
        }
        _hskWordCounts.value = counts
    }

    fun toggleHskLevel(context: Context, level: Int) {
        val current = _selectedHskLevels.value.toMutableSet()
        if (level in current) {
            current.remove(level)
        } else {
            current.add(level)
        }
        _selectedHskLevels.value = current
        saveHskSelection(context)
        refreshPracticePool(context)
    }

    fun toggleIncludeUserWords(context: Context) {
        _includeUserWords.value = !_includeUserWords.value
        saveHskSelection(context)
        refreshPracticePool(context)
    }

    fun showHskSelectionDialog() {
        _showHskSelectionDialog.value = true
    }

    fun hideHskSelectionDialog() {
        _showHskSelectionDialog.value = false
    }

    private fun getAvailableWords(context: Context): List<KanjiCard> {
        val allWords = mutableListOf<KanjiCard>()
        val lastSeenMap = loadHskLastSeenMap(context)

        for (level in _selectedHskLevels.value) {
            HskDataLoader.loadLevel(context, level)?.let { levelData ->
                allWords.addAll(HskDataLoader.hskWordsToCards(levelData, lastSeenMap))
            }
        }

        if (_includeUserWords.value) {
            allWords.addAll(_cards.value.filter { it.category == "user" })
        }

        return allWords
    }

    private fun getWordsNeedingReview(context: Context): List<KanjiCard> {
        return getAvailableWords(context).filter { it.needsReview || it.lastSeen > 0L }
    }

    private fun getNewWords(context: Context): List<KanjiCard> {
        return getAvailableWords(context).filter { it.lastSeen == 0L }
    }

    fun startSession(context: Context, mode: SessionMode) {
        appContext = context.applicationContext
        val availableWords = getAvailableWords(context)

        if (availableWords.isEmpty()) {
            _errorMessage.value = "No hay palabras disponibles. Selecciona niveles HSK o añade palabras."
            return
        }

        val sessionWords = when (mode) {
            SessionMode.REVIEW -> {
                val reviewWords = getWordsNeedingReview(context)
                if (reviewWords.isEmpty()) {
                    _errorMessage.value = "No hay palabras para repasar. Primero haz una sesión de palabras nuevas."
                    return
                }
                reviewWords.shuffled().take(_reviewWordCount.value)
            }
            SessionMode.NEW_WORDS -> {
                val newWords = getNewWords(context)
                if (newWords.isEmpty()) {
                    _errorMessage.value = "No hay palabras nuevas disponibles."
                    return
                }
                val uniqueWords = newWords.shuffled().take(_newWordsCount.value)
                val repetitions = _reviewWordCount.value / _newWordsCount.value
                val remainder = _reviewWordCount.value % _newWordsCount.value
                val repeatedWords = uniqueWords.flatMap { word -> List(repetitions) { word } } +
                        uniqueWords.take(remainder)
                repeatedWords.shuffled()
            }
        }

        _sessionWords.value = sessionWords
        _sessionWordIndex.value = 0
        _sessionMode.value = mode
        val durationMs = sessionWords.size * _sessionWordDurationMs.value
        _sessionDurationMs.value = durationMs
        _sessionTimeRemaining.value = durationMs
        _sessionReviewedCount.value = 0
        _sessionNewWordsCount.value = 0
        _isSessionActive.value = true
        _showSessionResult.value = false
        _sessionSentence.value = null
        _sessionSentenceExplanation.value = null
        _sessionSentenceSpeechDone.value = false
        _preloadedSentences.value = emptyMap()

        if (_sessionShowSentence.value) {
            startPreload()
        }

        startTimer()
        startWordAdvance()
    }

    private fun startPreload() {
        preloadJob?.cancel()
        preloadJob = viewModelScope.launch {
            val words = _sessionWords.value
            var next = 0
            while (_isSessionActive.value) {
                if (next >= words.size) break

                val currentIdx = _sessionWordIndex.value
                val lookaheadEnd = (currentIdx + PRELOAD_LOOKAHEAD).coerceAtMost(words.size)

                if (next < lookaheadEnd) {
                    val word = words[next]
                    if (!_preloadedSentences.value.containsKey(word.kanji)) {
                        val preloaded = try {
                            val sentence = generateSentenceRaw(word)
                            val explanation = try {
                                generateExplanationRaw(sentence)
                            } catch (e: Exception) {
                                Log.e("KanjiVM", "Error generando explicación de precarga", e)
                                null
                            }
                            SessionPreloaded(sentence, explanation)
                        } catch (e: Exception) {
                            Log.e("KanjiVM", "Error generando frase de precarga", e)
                            null
                        }

                        if (_isSessionActive.value && preloaded != null) {
                            _preloadedSentences.value = _preloadedSentences.value + (word.kanji to preloaded)
                        }
                    }
                    next++
                } else {
                    delay(200)
                }
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_sessionTimeRemaining.value > 0 && _isSessionActive.value) {
                delay(1000L)
                _sessionTimeRemaining.value -= 1000L
            }
            if (_isSessionActive.value) {
                endSession()
            }
        }
    }

    private fun startWordAdvance() {
        wordAdvanceJob?.cancel()
        wordAdvanceJob = viewModelScope.launch {
            while (_isSessionActive.value) {
                val word = getCurrentSessionWord()
                if (word != null) {
                    // Primero se escucha la palabra
                    _sessionWordSpeechDone.value = false
                    _pendingTtsText.value = word.kanji
                    // Luego se escucha la frase generada
                    playSessionSentence(word)
                }

                if (_isSessionActive.value) {
                    advanceSessionWord()
                    _sessionSentence.value = null
                    _sessionSentenceExplanation.value = null
                    _sessionSentenceSpeechDone.value = false
                    _sessionWordSpeechDone.value = false
                    _isLoadingSessionSentence.value = false
                }
            }
        }
    }

    private suspend fun playSessionSentence(word: KanjiCard) {
        if (!_sessionShowSentence.value) {
            delay(_sessionWordDurationMs.value)
            return
        }

        _sessionSentenceSpeechDone.value = false
        sessionSentenceSeq++
        val seq = sessionSentenceSeq
        _isLoadingSessionSentence.value = true

        val preloaded = waitForPreload(word)

        _isLoadingSessionSentence.value = false

        if (preloaded != null) {
            // Esperar a que termine el audio de la palabra antes de reproducir la frase
            withTimeoutOrNull(SESSION_SENTENCE_TIMEOUT_MS) {
                _sessionWordSpeechDone.first { it }
            }
            _sessionSentence.value = SessionSentencePayload(preloaded.sentence, seq)
            _sessionSentenceExplanation.value = preloaded.explanation

            val minDuration = _sessionWordDurationMs.value
            val start = android.os.SystemClock.elapsedRealtime()

            // Esperar a que termine el audio de la frase (lo reproduce la pantalla)
            withTimeoutOrNull(SESSION_SENTENCE_TIMEOUT_MS) {
                _sessionSentenceSpeechDone.first { it }
            }

            val elapsed = android.os.SystemClock.elapsedRealtime() - start
            if (elapsed < minDuration) {
                delay(minDuration - elapsed)
            }
        } else {
            // No se pudo precargar la frase, dar tiempo a la palabra
            delay(_sessionWordDurationMs.value)
        }
    }

    private suspend fun waitForPreload(word: KanjiCard): SessionPreloaded? {
        val deadline = android.os.SystemClock.elapsedRealtime() + SESSION_SENTENCE_TIMEOUT_MS
        while (android.os.SystemClock.elapsedRealtime() < deadline && _isSessionActive.value) {
            _preloadedSentences.value[word.kanji]?.let { return it }
            delay(250)
        }
        return null
    }

    fun markSessionSentenceSpeechDone(seq: Int) {
        if (seq == sessionSentenceSeq) {
            _sessionSentenceSpeechDone.value = true
        }
    }

    fun markSessionWordSpeechDone() {
        _sessionWordSpeechDone.value = true
    }

    private suspend fun generateSentenceRaw(word: KanjiCard): GeneratedSentence {
        val systemPrompt = """Eres un experto en ensenanza de chino mandarin.
Genera una frase en chino mandarin que contenga la palabra "${word.kanji}" (${word.pinyin} - ${word.meaning}).
La frase debe ser CORTA, sencilla y natural, de no mas de 6-8 caracteres, adecuada para estudiantes.

Responde UNICAMENTE en formato JSON, sin texto adicional:
{
    "chinese": "la frase en caracteres chinos",
    "meaning": "la traduccion al espanol"
}

IMPORTANTE:
- La frase DEBE contener la palabra "${word.kanji}"
- Debe ser una frase CORTA, completa y natural
- La traduccion debe ser clara y precisa
- SIEMPRE genera una frase DIFERENTE"""

        val topics = listOf(
            "una situacion cotidiana", "una conversacion entre amigos",
            "una descripcion de actividades", "una expresion de sentimientos",
            "una conversacion en una tienda", "una descripcion de comida",
            "una expresion de preferencias", "una pregunta sobre la familia",
            "una conversacion sobre estudios", "una descripcion del clima",
            "una expresion de tiempo", "una pregunta sobre hobbies",
            "una conversacion sobre viajes"
        )
        val randomTopic = topics.random()

        val userPrompt = "Genera una frase en chino que contenga la palabra '${word.kanji}' sobre $randomTopic. Asegurate de que sea diferente a cualquier frase que hayas generado antes."

        val request = DeepSeekRequest(
            model = "deepseek-chat",
            messages = listOf(
                ChatMessage(role = "system", content = systemPrompt),
                ChatMessage(role = "user", content = userPrompt)
            ),
            temperature = 1.0
        )

        val response = apiService.sendMessage("Bearer ${ApiConfig.DEEPSEEK_API_KEY}", request)
        val content = response.choices.firstOrNull()?.message?.content ?: ""

        val jsonStr = content
            .replace(Regex("```json\\s*"), "")
            .replace(Regex("```\\s*"), "")
            .trim()

        val startIndex = jsonStr.indexOf("{")
        val endIndex = jsonStr.lastIndexOf("}")

        if (startIndex != -1 && endIndex != -1) {
            val extractedJson = jsonStr.substring(startIndex, endIndex + 1)
            val sentenceJson = Gson().fromJson(extractedJson, SentenceJson::class.java)

            val pinyinPairs = PinyinUtils.chineseToPinyinGrouped(sentenceJson.chinese)
            val pinyin = pinyinPairs.joinToString(" ") { it.second }

            return GeneratedSentence(
                chinese = sentenceJson.chinese,
                pinyin = pinyin,
                meaning = sentenceJson.meaning
            )
        }

        throw IOException("No se pudo extraer la frase del JSON")
    }

    private suspend fun generateExplanationRaw(sentence: GeneratedSentence): String {
        val systemPrompt = """Eres un experto en ensenanza de chino mandarin. Explicas textos en chino en espanol,
incluyendo siempre el pinyin (pronunciacion) de las palabras en el desglose.
El pinyin siempre debe ir en negrita.

Explica el siguiente texto en chino siguiendo EXACTAMENTE este formato:

Primero escribe la traduccion de la frase al espanol, luego el desglose palabra por palabra con:
   - Caracteres chinos (en negrita con **)
   - Pinyin de esa palabra (en negrita con **)
   - Traduccion al espanol

REGLAS IMPORTANTES PARA EL PINYIN:
- El pinyin SIEMPRE debe estar en negrita usando **pinyin**
- El pinyin de una misma palabra NUNCA debe ir separado
- Sigue SIEMPRE el formato del ejemplo
- Separar los pinyin de una misma palabra es un ERROR
- No poner titulos del tipo "Traduccion de la frase al espanol:" o "1. Primero:" o "2. Segundo:"
- Simplemente escribe la traduccion seguida del desglose palabra por palabra
- Despues de una coma haz SIEMPRE un salto de linea"""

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
        return response.choices.firstOrNull()?.message?.content ?: ""
    }

    fun consumePendingTts() {
        _pendingTtsText.value = null
    }

    private fun advanceSessionWord() {
        val words = _sessionWords.value
        if (words.isEmpty()) return

        val nextIndex = (_sessionWordIndex.value + 1) % words.size
        _sessionWordIndex.value = nextIndex
        _sessionReviewedCount.value++

        val word = words[nextIndex]
        updateWordLastSeen(word)
    }

    private fun updateWordLastSeen(word: KanjiCard) {
        val now = System.currentTimeMillis()
        val updatedCards = _cards.value.map { card ->
            if (card.kanji == word.kanji) {
                card.copy(lastSeen = now)
            } else {
                card
            }
        }
        _cards.value = updatedCards

        val hskUpdated = _sessionWords.value.map { card ->
            if (card.kanji == word.kanji) {
                card.copy(lastSeen = now)
            } else {
                card
            }
        }
        _sessionWords.value = hskUpdated

        if (word.category == "hsk") {
            saveHskLastSeen(word.kanji, now)
        }
    }

    private fun saveHskLastSeen(kanji: String, timestamp: Long) {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong("hsk_lastseen_$kanji", timestamp).apply()
    }

    fun loadHskLastSeenMap(context: Context): Map<String, Long> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val result = mutableMapOf<String, Long>()
        for ((key, value) in prefs.all) {
            if (key.startsWith("hsk_lastseen_") && value is Long) {
                result[key.removePrefix("hsk_lastseen_")] = value
            }
        }
        return result
    }

    fun markWordNeedsReview(word: KanjiCard) {
        val updatedCards = _cards.value.map { card ->
            if (card.kanji == word.kanji) {
                card.copy(needsReview = true)
            } else {
                card
            }
        }
        _cards.value = updatedCards

        val updatedSession = _sessionWords.value.map { card ->
            if (card.kanji == word.kanji) {
                card.copy(needsReview = true)
            } else {
                card
            }
        }
        _sessionWords.value = updatedSession
    }

    fun markWordKnown(word: KanjiCard) {
        val updatedCards = _cards.value.map { card ->
            if (card.kanji == word.kanji) {
                card.copy(needsReview = false)
            } else {
                card
            }
        }
        _cards.value = updatedCards

        val updatedSession = _sessionWords.value.map { card ->
            if (card.kanji == word.kanji) {
                card.copy(needsReview = false)
            } else {
                card
            }
        }
        _sessionWords.value = updatedSession
        _sessionNewWordsCount.value++
    }

    fun endSession() {
        _isSessionActive.value = false
        _showSessionResult.value = true
        timerJob?.cancel()
        wordAdvanceJob?.cancel()
        preloadJob?.cancel()
        _sessionSentence.value = null
        _sessionSentenceExplanation.value = null
        _sessionSentenceSpeechDone.value = false
        _sessionWordSpeechDone.value = false
        _isLoadingSessionSentence.value = false
        _preloadedSentences.value = emptyMap()
    }

    fun hideSessionResult() {
        _showSessionResult.value = false
    }

    fun getCurrentSessionWord(): KanjiCard? {
        val words = _sessionWords.value
        val index = _sessionWordIndex.value
        return if (index in words.indices) words[index] else null
    }

    fun formatTimeRemaining(): String {
        val seconds = _sessionTimeRemaining.value / 1000
        val minutes = seconds / 60
        val secs = seconds % 60
        return "%02d:%02d".format(minutes, secs)
    }

    fun addCard(context: Context, kanji: String, pinyin: String, meaning: String, strokes: Int? = null) {
        if (kanji.isBlank()) {
            _errorMessage.value = "El hànzì no puede estar vacío"
            return
        }

        viewModelScope.launch {
            try {
                val newCard = KanjiCard(
                    kanji = kanji.trim(),
                    pinyin = pinyin.trim(),
                    meaning = meaning.trim(),
                    strokes = strokes,
                    category = "user"
                )

                if (_cards.value.any { it.kanji == newCard.kanji }) {
                    _errorMessage.value = "Este hànzì ya existe en la lista"
                    return@launch
                }

                _cards.value = _cards.value + newCard
                saveCards(context)
                _successMessage.value = "Hànzì añadido correctamente"
                _showAddDialog.value = false

                kotlinx.coroutines.delay(2000)
                _successMessage.value = null
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al añadir tarjeta: ${e.message}", e)
                _errorMessage.value = "Error al añadir el hànzì: ${e.message}"
            }
        }
    }

    fun importFromJson(context: Context, jsonString: String) {
        viewModelScope.launch {
            try {
                val type = object : TypeToken<List<KanjiCardJson>>() {}.type
                val importedCards = Gson().fromJson<List<KanjiCardJson>>(jsonString, type)

                if (importedCards.isEmpty()) {
                    _errorMessage.value = "El JSON no contiene tarjetas válidas"
                    return@launch
                }

                val newCards = importedCards.map { jsonCard ->
                    KanjiCard(
                        kanji = jsonCard.kanji ?: "",
                        pinyin = jsonCard.pinyin ?: "",
                        meaning = jsonCard.meaning ?: "",
                        strokes = jsonCard.strokes,
                        category = "user"
                    )
                }.filter { it.kanji.isNotBlank() }

                if (newCards.isEmpty()) {
                    _errorMessage.value = "No se encontraron hànzì válidos en el JSON"
                    return@launch
                }

                val existingKanjis = _cards.value.map { it.kanji }.toSet()
                val cardsToAdd = newCards.filter { it.kanji !in existingKanjis }

                if (cardsToAdd.isEmpty()) {
                    _errorMessage.value = "Todos los hànzì del JSON ya existen en la lista"
                    return@launch
                }

                _cards.value = _cards.value + cardsToAdd
                saveCards(context)
                _successMessage.value = "${cardsToAdd.size} hànzì importados correctamente"
                _showAddDialog.value = false

                kotlinx.coroutines.delay(2000)
                _successMessage.value = null
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al importar JSON: ${e.message}", e)
                _errorMessage.value = "Error al importar JSON: ${e.message}"
            }
        }
    }

    fun deleteCard(context: Context, card: KanjiCard) {
        if (card.category != "user") {
            _errorMessage.value = "Solo puedes eliminar tus propias palabras"
            return
        }
        viewModelScope.launch {
            try {
                _cards.value = _cards.value.filter { it.id != card.id }

                if (_currentCardIndex.value >= _cards.value.size && _cards.value.isNotEmpty()) {
                    _currentCardIndex.value = _cards.value.size - 1
                } else if (_cards.value.isEmpty()) {
                    _currentCardIndex.value = 0
                }

                _isFlipped.value = false
                saveCards(context)
                _successMessage.value = "Hànzì eliminado"

                kotlinx.coroutines.delay(2000)
                _successMessage.value = null
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al eliminar tarjeta: ${e.message}", e)
                _errorMessage.value = "Error al eliminar el hànzì: ${e.message}"
            }
        }
    }

    fun nextCard() {
        if (_practiceCards.value.isEmpty()) return
        _currentCardIndex.value = (_currentCardIndex.value + 1) % _practiceCards.value.size
        _isFlipped.value = false
    }

    fun previousCard() {
        if (_practiceCards.value.isEmpty()) return
        _currentCardIndex.value = if (_currentCardIndex.value == 0) {
            _practiceCards.value.size - 1
        } else {
            _currentCardIndex.value - 1
        }
        _isFlipped.value = false
    }

    fun flipCard() {
        _isFlipped.value = !_isFlipped.value
    }

    fun showAddDialog() {
        _showAddDialog.value = true
    }

    fun hideAddDialog() {
        _showAddDialog.value = false
        _errorMessage.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun getCurrentCard(): KanjiCard? {
        if (_isQuizMode.value && _quizCards.value.isNotEmpty()) {
            val index = _currentCardIndex.value
            return if (index >= 0 && index < _quizCards.value.size) {
                _quizCards.value[index]
            } else {
                null
            }
        } else {
            val index = _currentCardIndex.value
            return if (index >= 0 && index < _practiceCards.value.size) {
                _practiceCards.value[index]
            } else {
                null
            }
        }
    }

    fun showQuizCountDialog() {
        _showQuizCountDialog.value = true
    }

    fun hideQuizCountDialog() {
        _showQuizCountDialog.value = false
    }

    fun startQuizMode(count: Int) {
        if (_practiceCards.value.isEmpty()) {
            _errorMessage.value = "No hay palabras para practicar. Selecciona niveles HSK o añade palabras."
            return
        }

        val availableCount = minOf(count, _practiceCards.value.size)
        _quizCardCount.value = availableCount

        _quizOptions.value = emptyList()
        _correctAnswerIndex.value = -1
        _selectedAnswerIndex.value = null
        _isAnswerCorrect.value = null

        val shuffledCards = _practiceCards.value.shuffled().take(availableCount)
        _quizCards.value = shuffledCards
        _currentCardIndex.value = 0
        _isQuizMode.value = true

        generateQuizOptions()
        _showQuizCountDialog.value = false
    }

    fun toggleQuizMode() {
        if (_isQuizMode.value) {
            _isQuizMode.value = false
            resetQuizState()
            _currentCardIndex.value = 0
        } else {
            showQuizCountDialog()
        }
    }

    private fun generateQuizOptions() {
        val currentCard = getCurrentCard() ?: return
        val correctPinyin = currentCard.pinyin

        // Distractores con pinyin distinto al correcto y sin repetirse entre sí
        val distractors = _practiceCards.value
            .filter { it.kanji != currentCard.kanji && it.pinyin != correctPinyin }
            .map { it.pinyin }
            .distinct()
        val incorrectOptions = if (distractors.size >= 3) {
            distractors.shuffled().take(3)
        } else {
            val genericPinyin = listOf("mā", "nǐ", "hǎo", "shì", "wǒ", "tā", "zài", "yǒu")
                .filter { it != correctPinyin && it !in distractors }
            (distractors + genericPinyin.shuffled()).take(3)
        }

        val allOptions = (listOf(correctPinyin) + incorrectOptions).shuffled()
        _quizOptions.value = allOptions
        _correctAnswerIndex.value = allOptions.indexOf(correctPinyin)
        _selectedAnswerIndex.value = null
        _isAnswerCorrect.value = null
    }

    fun selectQuizAnswer(index: Int, onPlayAudio: (String) -> Unit) {
        if (_selectedAnswerIndex.value != null) return

        _selectedAnswerIndex.value = index
        val isCorrect = index == _correctAnswerIndex.value
        _isAnswerCorrect.value = isCorrect

        val currentCard = getCurrentCard()
        if (currentCard != null) {
            onPlayAudio(currentCard.kanji)
        }
    }

    fun nextQuizCard() {
        if (_quizCards.value.isEmpty()) return
        val nextIndex = (_currentCardIndex.value + 1) % _quizCards.value.size
        _currentCardIndex.value = nextIndex
        _isFlipped.value = false
        generateQuizOptions()
    }

    fun previousQuizCard() {
        if (_quizCards.value.isEmpty()) return
        val prevIndex = if (_currentCardIndex.value == 0) {
            _quizCards.value.size - 1
        } else {
            _currentCardIndex.value - 1
        }
        _currentCardIndex.value = prevIndex
        _isFlipped.value = false
        generateQuizOptions()
    }

    private fun resetQuizState() {
        _quizOptions.value = emptyList()
        _correctAnswerIndex.value = -1
        _selectedAnswerIndex.value = null
        _isAnswerCorrect.value = null
        _quizCards.value = emptyList()
    }

    fun getQuizTotalCards(): Int {
        return if (_isQuizMode.value) {
            _quizCards.value.size
        } else {
            _practiceCards.value.size
        }
    }

    fun getQuizCurrentIndex(): Int {
        return _currentCardIndex.value
    }

    fun showReviewDialog() {
        _showReviewDialog.value = true
    }

    fun hideReviewDialog() {
        _showReviewDialog.value = false
    }

    fun reviewCardsWithAI(context: Context) {
        if (_cards.value.isEmpty()) {
            _errorMessage.value = "No hay tarjetas para revisar"
            return
        }

        viewModelScope.launch {
            _isReviewingWithAI.value = true
            _errorMessage.value = null
            _reviewResults.value = emptyList()

            try {
                val cardsJson = _cards.value.joinToString(",\n") { card ->
                    """{
        "kanji": "${card.kanji}",
        "pinyin": "${card.pinyin}",
        "meaning": "${card.meaning}"
    }"""
                }

                val systemPrompt = """Eres un experto en enseñanza de chino mandarín.
Tu tarea es revisar una lista de hànzì (caracteres chinos) y verificar si hay errores en:
1. El carácter hànzì (debe ser un carácter chino válido)
2. El pinyin (DEBE ser la pronunciación correcta del carácter con los tonos marcados correctamente)
3. El significado (debe ser la traducción correcta al español)

IMPORTANTE sobre el pinyin:
- Debes verificar que el pinyin sea exactamente correcto para el carácter dado
- Los tonos deben estar marcados correctamente (ā, á, ǎ, à, etc.)
- Si el pinyin es incorrecto o está incompleto, DEBES proporcionar el pinyin correcto en "correctedPinyin"
- Ejemplos de errores comunes: falta de tonos, tonos incorrectos, pinyin incorrecto

Responde ÚNICAMENTE en formato JSON, sin texto adicional. Para cada hànzì, indica si tiene errores y proporciona las correcciones si es necesario.

Formato de respuesta:
[
  {
    "kanji": "人",
    "hasErrors": false,
    "errors": []
  },
  {
    "kanji": "水",
    "hasErrors": true,
    "errors": ["El pinyin 'shui' es incorrecto, debería ser 'shuǐ' con el tono marcado"],
    "correctedPinyin": "shuǐ"
  }
]

Si no hay errores, deja "errors" como array vacío y no incluyas campos de corrección.
SIEMPRE verifica el pinyin cuidadosamente y corrige cualquier error encontrado."""

                val userPrompt = """Revisa los siguientes hànzì y verifica si hay errores en el carácter, pinyin o significado.
ESPECIALMENTE verifica que el pinyin sea correcto y tenga los tonos marcados adecuadamente.

[$cardsJson]

Para cada hànzì:
- Verifica que el carácter sea válido
- Verifica que el pinyin sea correcto y tenga los tonos marcados (ā, á, ǎ, à, etc.)
- Verifica que el significado sea apropiado
- Si encuentras errores, proporciona las correcciones en los campos correspondientes

Responde con un array JSON donde cada elemento corresponde a un hànzì de la lista, en el mismo orden."""

                val request = DeepSeekRequest(
                    model = "deepseek-chat",
                    messages = listOf(
                        ChatMessage(role = "system", content = systemPrompt),
                        ChatMessage(role = "user", content = userPrompt)
                    ),
                    temperature = 0.3
                )

                val response = apiService.sendMessage("Bearer ${ApiConfig.DEEPSEEK_API_KEY}", request)
                val aiResponse = response.choices.firstOrNull()?.message?.content ?: ""

                var jsonString = aiResponse.trim()
                jsonString = jsonString.removePrefix("```json").removePrefix("```")
                jsonString = jsonString.removeSuffix("```").trim()

                val startIndex = jsonString.indexOf('[')
                val endIndex = jsonString.lastIndexOf(']')

                if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
                    jsonString = jsonString.substring(startIndex, endIndex + 1)
                }

                val reviewType = object : TypeToken<List<Map<String, Any>>>() {}.type
                val reviewData = Gson().fromJson<List<Map<String, Any>>>(jsonString, reviewType)

                val results = mutableListOf<CardReviewResult>()

                _cards.value.forEachIndexed { index, card ->
                    val reviewItem = reviewData?.getOrNull(index)
                    if (reviewItem != null) {
                        val hasErrors = reviewItem["hasErrors"] as? Boolean ?: false
                        val errorsList = (reviewItem["errors"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                        val correctedKanji = reviewItem["correctedKanji"] as? String
                        val correctedPinyin = reviewItem["correctedPinyin"] as? String
                        val correctedMeaning = reviewItem["correctedMeaning"] as? String

                        results.add(
                            CardReviewResult(
                                card = card,
                                hasErrors = hasErrors,
                                errors = errorsList,
                                correctedKanji = correctedKanji,
                                correctedPinyin = correctedPinyin,
                                correctedMeaning = correctedMeaning
                            )
                        )
                    } else {
                        results.add(
                            CardReviewResult(
                                card = card,
                                hasErrors = false,
                                errors = emptyList()
                            )
                        )
                    }
                }

                _reviewResults.value = results
                _isReviewingWithAI.value = false
                _showReviewDialog.value = true

                val errorCount = results.count { it.hasErrors }
                if (errorCount == 0) {
                    _successMessage.value = "Todos los hànzì están correctos"
                } else {
                    _successMessage.value = "Se encontraron $errorCount hànzì con errores"
                }

            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al revisar con IA: ${e.message}", e)
                _errorMessage.value = "Error al revisar con IA: ${e.message}"
                _isReviewingWithAI.value = false
            }
        }
    }

    fun applyCorrections(context: Context, results: List<CardReviewResult>) {
        viewModelScope.launch {
            try {
                val updatedCards = _cards.value.map { card ->
                    val result = results.find { it.card.id == card.id }
                    if (result != null && result.hasErrors) {
                        card.copy(
                            kanji = result.correctedKanji ?: card.kanji,
                            pinyin = result.correctedPinyin ?: card.pinyin,
                            meaning = result.correctedMeaning ?: card.meaning
                        )
                    } else {
                        card
                    }
                }

                _cards.value = updatedCards
                saveCards(context)
                _successMessage.value = "Correcciones aplicadas correctamente"
                _showReviewDialog.value = false

                kotlinx.coroutines.delay(2000)
                _successMessage.value = null
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al aplicar correcciones: ${e.message}", e)
                _errorMessage.value = "Error al aplicar correcciones: ${e.message}"
            }
        }
    }

    fun generateWithAIAndAdd(context: Context, query: String) {
        viewModelScope.launch {
            _isGeneratingWithAI.value = true
            _errorMessage.value = null

            try {
                val systemPrompt = """Eres un experto en enseñanza de chino mandarín.
Cuando el usuario te pida información sobre hànzì (caracteres chinos), debes responder
ÚNICAMENTE en el siguiente formato JSON, sin texto adicional:

Si hay UN solo carácter o palabra:
{
  "kanji": "字",
  "pinyin": "zì",
  "meaning": "carácter, letra"
}

Si hay MÚLTIPLES caracteres o palabras, responde con un array:
[
  {
    "kanji": "人",
    "pinyin": "rén",
    "meaning": "persona"
  }
]

IMPORTANTE:
- Si el usuario escribe caracteres chinos, genera información para CADA carácter individual
- Si el usuario escribe palabras en español separadas por comas o espacios, genera un hànzì relevante para CADA palabra
- Responde SIEMPRE en formato JSON válido"""

                val userPrompt = when {
                    query.contains(Regex("[\\u4e00-\\u9fff]")) -> {
                        "Dame la información de cada hànzì en el siguiente texto: $query"
                    }
                    else -> {
                        "Para cada palabra en el siguiente texto, sugiere un hànzì relevante: $query"
                    }
                }

                val messages = listOf(
                    ChatMessage(role = "system", content = systemPrompt),
                    ChatMessage(role = "user", content = userPrompt)
                )

                val response = apiService.sendMessage(
                    authorization = "Bearer ${ApiConfig.DEEPSEEK_API_KEY}",
                    request = DeepSeekRequest(
                        model = "deepseek-chat",
                        messages = messages,
                        temperature = 0.3
                    )
                )

                val aiResponse = response.choices.firstOrNull()?.message?.content ?: ""

                val jsonMatch = Regex("""(\[.*?\]|\{.*?\})""", RegexOption.DOT_MATCHES_ALL).find(aiResponse)
                val jsonString = jsonMatch?.value ?: aiResponse

                val cardsToAdd = mutableListOf<KanjiCard>()

                try {
                    val arrayType = object : TypeToken<List<KanjiCardJson>>() {}.type
                    val arrayResult = Gson().fromJson<List<KanjiCardJson>>(jsonString, arrayType)

                    if (arrayResult != null && arrayResult.isNotEmpty()) {
                        arrayResult.forEach { jsonCard ->
                            val kanji = jsonCard.kanji?.trim() ?: ""
                            val pinyin = jsonCard.pinyin?.trim() ?: ""
                            val meaning = jsonCard.meaning?.trim() ?: ""

                            if (kanji.isNotBlank() && pinyin.isNotBlank() && meaning.isNotBlank()) {
                                cardsToAdd.add(
                                    KanjiCard(
                                        kanji = kanji,
                                        pinyin = pinyin,
                                        meaning = meaning,
                                        strokes = jsonCard.strokes,
                                        category = "user"
                                    )
                                )
                            }
                        }
                    }
                } catch (e: Exception) {
                    try {
                        val objectType = object : TypeToken<KanjiCardJson>() {}.type
                        val result = Gson().fromJson<KanjiCardJson>(jsonString, objectType)

                        val kanji = result?.kanji?.trim() ?: ""
                        val pinyin = result?.pinyin?.trim() ?: ""
                        val meaning = result?.meaning?.trim() ?: ""

                        if (kanji.isNotBlank() && pinyin.isNotBlank() && meaning.isNotBlank()) {
                            cardsToAdd.add(
                                KanjiCard(
                                    kanji = kanji,
                                    pinyin = pinyin,
                                    meaning = meaning,
                                    strokes = result?.strokes,
                                    category = "user"
                                )
                            )
                        }
                    } catch (e2: Exception) {
                        Log.e("KanjiVM", "Error al parsear JSON: ${e2.message}", e2)
                    }
                }

                if (cardsToAdd.isEmpty()) {
                    _errorMessage.value = "La IA no pudo generar información válida."
                    return@launch
                }

                val existingKanjis = _cards.value.map { it.kanji }.toSet()
                val newCards = cardsToAdd.filter { it.kanji !in existingKanjis }

                if (newCards.isEmpty()) {
                    _errorMessage.value = "Todos los hànzì generados ya existen"
                    return@launch
                }

                _cards.value = _cards.value + newCards
                saveCards(context)

                val message = if (newCards.size == 1) {
                    "Hànzì generado y añadido correctamente"
                } else {
                    "${newCards.size} hànzì generados y añadidos"
                }
                _successMessage.value = message
                _showAddDialog.value = false

                kotlinx.coroutines.delay(2000)
                _successMessage.value = null
            } catch (e: HttpException) {
                Log.e("KanjiVM", "Error HTTP: ${e.code()}", e)
                _errorMessage.value = "Error al conectar con la IA: ${e.message}"
            } catch (e: IOException) {
                Log.e("KanjiVM", "Error de red: ${e.message}", e)
                _errorMessage.value = "Error de conexión. Verifica tu internet."
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error al generar con IA: ${e.message}", e)
                _errorMessage.value = "Error al generar con IA: ${e.message}"
            } finally {
                _isGeneratingWithAI.value = false
            }
        }
    }

    fun refreshLearnedWords(context: Context) {
        _learnedWords.value = getAvailableWords(context).filter { it.lastSeen > 0L }
    }

    fun selectLearnedWord(word: KanjiCard?) {
        _selectedLearnedWord.value = word
        _generatedSentence.value = null
        _showSentenceText.value = false
        _sentenceExplanation.value = null
        _showSentenceExplanation.value = false
    }

    fun generateSentenceForWord(context: Context, word: KanjiCard) {
        if (_isGeneratingSentence.value) return

        _isGeneratingSentence.value = true
        _generatedSentence.value = null
        _showSentenceText.value = false
        _sentenceExplanation.value = null
        _showSentenceExplanation.value = false

        viewModelScope.launch {
            try {
                val systemPrompt = """Eres un experto en ensenanza de chino mandarin.
Genera una frase en chino mandarin que contenga la palabra "${word.kanji}" (${word.pinyin} - ${word.meaning}).
La frase debe ser natural, util y practica para estudiantes.

Responde UNICAMENTE en formato JSON, sin texto adicional:
{
    "chinese": "la frase en caracteres chinos",
    "meaning": "la traduccion al espanol"
}

IMPORTANTE:
- La frase DEBE contener la palabra "${word.kanji}"
- Debe ser una frase completa y natural
- La traduccion debe ser clara y precisa
- SIEMPRE genera una frase DIFERENTE"""

                val topics = listOf(
                    "una situacion cotidiana", "una conversacion entre amigos",
                    "una descripcion de actividades", "una expresion de sentimientos",
                    "una conversacion en una tienda", "una descripcion de comida",
                    "una expresion de preferencias", "una pregunta sobre la familia",
                    "una conversacion sobre estudios", "una descripcion del clima",
                    "una expresion de tiempo", "una pregunta sobre hobbies",
                    "una conversacion sobre viajes"
                )
                val randomTopic = topics.random()

                val userPrompt = "Genera una frase en chino que contenga la palabra '${word.kanji}' sobre $randomTopic. Asegurate de que sea diferente a cualquier frase que hayas generado antes."

                val request = DeepSeekRequest(
                    model = "deepseek-chat",
                    messages = listOf(
                        ChatMessage(role = "system", content = systemPrompt),
                        ChatMessage(role = "user", content = userPrompt)
                    ),
                    temperature = 1.0
                )

                val response = apiService.sendMessage("Bearer ${ApiConfig.DEEPSEEK_API_KEY}", request)
                val content = response.choices.firstOrNull()?.message?.content ?: ""

                val jsonStr = content
                    .replace(Regex("```json\\s*"), "")
                    .replace(Regex("```\\s*"), "")
                    .trim()

                val startIndex = jsonStr.indexOf("{")
                val endIndex = jsonStr.lastIndexOf("}")

                if (startIndex != -1 && endIndex != -1) {
                    val extractedJson = jsonStr.substring(startIndex, endIndex + 1)
                    val sentenceJson = Gson().fromJson(extractedJson, SentenceJson::class.java)

                    val pinyinPairs = PinyinUtils.chineseToPinyinGrouped(sentenceJson.chinese)
                    val pinyin = pinyinPairs.joinToString(" ") { it.second }

                    _generatedSentence.value = GeneratedSentence(
                        chinese = sentenceJson.chinese,
                        pinyin = pinyin,
                        meaning = sentenceJson.meaning
                    )
                }
            } catch (e: HttpException) {
                Log.e("KanjiVM", "Error HTTP: ${e.code()}", e)
                _errorMessage.value = "Error del servidor: ${e.code()}"
            } catch (e: IOException) {
                Log.e("KanjiVM", "Error de red", e)
                _errorMessage.value = "Error de conexion. Verifica tu internet."
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error generando frase", e)
                _errorMessage.value = "Error al generar frase: ${e.message}"
            } finally {
                _isGeneratingSentence.value = false
            }
        }
    }

    fun toggleShowSentenceText() {
        _showSentenceText.value = !_showSentenceText.value
    }

    fun requestSentenceExplanation() {
        val sentence = _generatedSentence.value ?: return
        if (_isLoadingExplanation.value) return

        if (_sentenceExplanation.value != null) {
            _showSentenceExplanation.value = !_showSentenceExplanation.value
            return
        }

        _isLoadingExplanation.value = true

        viewModelScope.launch {
            try {
                val systemPrompt = """Eres un experto en ensenanza de chino mandarin. Explicas textos en chino en espanol,
incluyendo siempre el pinyin (pronunciacion) de las palabras en el desglose.
El pinyin siempre debe ir en negrita.

Explica el siguiente texto en chino siguiendo EXACTAMENTE este formato:

Primero escribe la traduccion de la frase al espanol, luego el desglose palabra por palabra con:
   - Caracteres chinos (en negrita con **)
   - Pinyin de esa palabra (en negrita con **)
   - Traduccion al espanol

REGLAS IMPORTANTES PARA EL PINYIN:
- El pinyin SIEMPRE debe estar en negrita usando **pinyin**
- El pinyin de una misma palabra NUNCA debe ir separado
- Sigue SIEMPRE el formato del ejemplo
- Separar los pinyin de una misma palabra es un ERROR
- No poner titulos del tipo "Traduccion de la frase al espanol:" o "1. Primero:" o "2. Segundo:"
- Simplemente escribe la traduccion seguida del desglose palabra por palabra
- Despues de una coma haz SIEMPRE un salto de linea"""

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
                val explanation = response.choices.firstOrNull()?.message?.content ?: ""

                _sentenceExplanation.value = explanation
                _showSentenceExplanation.value = true
            } catch (e: Exception) {
                Log.e("KanjiVM", "Error explicando frase", e)
                _errorMessage.value = "Error al explicar: ${e.message}"
            } finally {
                _isLoadingExplanation.value = false
            }
        }
    }

    private data class SentenceJson(val chinese: String, val meaning: String)

    private data class KanjiCardJson(
        val kanji: String?,
        val pinyin: String?,
        val meaning: String?,
        val strokes: Int? = null
    )
}
