package com.example.mandarinchat.ui.youtube

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandarinchat.data.YoutubePracticeDeck
import com.example.mandarinchat.youtube.YoutubeNoChineseSubtitlesException
import com.example.mandarinchat.youtube.YoutubePracticeStore
import com.example.mandarinchat.youtube.YoutubeSubtitleFetcher
import com.example.mandarinchat.youtube.YoutubeVocabularyBuilder
import com.example.mandarinchat.youtube.YoutubeWordTranslator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class YoutubePhase { SPANISH, CHINESE, PAUSED, FINISHED }

class YoutubePracticeViewModel : ViewModel() {

    companion object {
        // Mismo ajuste que "Práctica de Hànzì" (session_word_duration)
        private const val PREFS_NAME = "kanji_flashcards_prefs"
        private const val KEY_WORD_DURATION = "session_word_duration"
        private const val DEFAULT_WORD_DURATION_MS = 12_000L
    }

    private val _decks = MutableStateFlow<List<YoutubePracticeDeck>>(emptyList())
    val decks: StateFlow<List<YoutubePracticeDeck>> = _decks.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _analysisStatus = MutableStateFlow("")
    val analysisStatus: StateFlow<String> = _analysisStatus.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _activeDeck = MutableStateFlow<YoutubePracticeDeck?>(null)
    val activeDeck: StateFlow<YoutubePracticeDeck?> = _activeDeck.asStateFlow()

    private val _phase = MutableStateFlow(YoutubePhase.SPANISH)
    val phase: StateFlow<YoutubePhase> = _phase.asStateFlow()

    private val _wordDurationMs = MutableStateFlow(DEFAULT_WORD_DURATION_MS)
    val wordDurationMs: StateFlow<Long> = _wordDurationMs.asStateFlow()

    private var sessionJob: Job? = null
    private var appContext: Context? = null

    fun load(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        viewModelScope.launch {
            val (decks, duration) = withContext(Dispatchers.IO) {
                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                YoutubePracticeStore.loadAll(ctx) to
                        prefs.getLong(KEY_WORD_DURATION, DEFAULT_WORD_DURATION_MS).coerceIn(6_000L, 60_000L)
            }
            _decks.value = decks
            _wordDurationMs.value = duration
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Analiza el video: si ya hay un repaso guardado lo abre; si no, descarga los
     * subtítulos, extrae las palabras, traduce las que no están en HSK y guarda el repaso.
     */
    fun analyze(context: Context, url: String) {
        if (_isAnalyzing.value) return
        val videoId = YoutubeSubtitleFetcher.extractVideoId(url)
        if (videoId == null) {
            _errorMessage.value = "Enlace de YouTube no válido"
            return
        }
        val ctx = context.applicationContext
        appContext = ctx
        val canonicalUrl = "https://www.youtube.com/watch?v=$videoId"

        viewModelScope.launch {
            _isAnalyzing.value = true
            _errorMessage.value = null
            try {
                val existing = withContext(Dispatchers.IO) { YoutubePracticeStore.load(ctx, videoId) }
                if (existing != null) {
                    openDeck(existing)
                    return@launch
                }

                _analysisStatus.value = "Descargando subtítulos..."
                val deck = withContext(Dispatchers.IO) {
                    val subtitles = YoutubeSubtitleFetcher.fetch(canonicalUrl)
                    _analysisStatus.value = "Analizando ${subtitles.cues.size} frases..."

                    val items = YoutubeVocabularyBuilder.buildItems(ctx, subtitles.cues)
                    if (items.isEmpty()) {
                        throw IllegalStateException("No se encontraron palabras chinas en los subtítulos")
                    }

                    val translations = YoutubeWordTranslator.translate(items) { done, total ->
                        _analysisStatus.value = "Traduciendo palabras fuera de HSK: $done/$total"
                    }
                    val finalItems = items.map { item ->
                        if (item.meaning.isBlank()) item.copy(meaning = translations[item.chinese].orEmpty()) else item
                    }

                    YoutubePracticeDeck(
                        videoId = videoId,
                        videoUrl = canonicalUrl,
                        title = subtitles.videoTitle.ifBlank { canonicalUrl },
                        trackLabel = subtitles.trackLabel,
                        hasPinyin = subtitles.hasPinyin,
                        createdAt = System.currentTimeMillis(),
                        items = finalItems
                    ).also { YoutubePracticeStore.save(ctx, it) }
                }

                _decks.value = withContext(Dispatchers.IO) { YoutubePracticeStore.loadAll(ctx) }
                openDeck(deck)
            } catch (e: YoutubeNoChineseSubtitlesException) {
                _errorMessage.value = e.message
            } catch (e: Exception) {
                _errorMessage.value = "No se pudo analizar el video: ${e.message}"
            } finally {
                _isAnalyzing.value = false
                _analysisStatus.value = ""
            }
        }
    }

    fun openDeck(deck: YoutubePracticeDeck) {
        if (deck.items.isEmpty()) {
            _errorMessage.value = "El repaso no tiene palabras"
            return
        }
        _activeDeck.value = deck
        startLoop()
    }

    fun pause() {
        sessionJob?.cancel()
        sessionJob = null
        if (_activeDeck.value != null) _phase.value = YoutubePhase.PAUSED
    }

    /** Al reanudar, la palabra actual empieza de nuevo por la fase en español. */
    fun resume() {
        if (_activeDeck.value != null) startLoop()
    }

    fun exitSession(context: Context) {
        sessionJob?.cancel()
        sessionJob = null
        _activeDeck.value = null
        _phase.value = YoutubePhase.SPANISH
        val ctx = context.applicationContext
        viewModelScope.launch {
            _decks.value = withContext(Dispatchers.IO) { YoutubePracticeStore.loadAll(ctx) }
        }
    }

    fun deleteDeck(context: Context, videoId: String) {
        val ctx = context.applicationContext
        viewModelScope.launch {
            _decks.value = withContext(Dispatchers.IO) {
                YoutubePracticeStore.delete(ctx, videoId)
                YoutubePracticeStore.loadAll(ctx)
            }
        }
    }

    /**
     * Cada palabra: 1) significado en español durante T ms,
     * 2) palabra en chino + pinyin + significado durante T ms (con TTS al empezar).
     * Total por palabra: 2T.
     */
    private fun startLoop() {
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            val deck = _activeDeck.value ?: return@launch
            val total = deck.items.size
            var index = deck.currentIndex.coerceIn(0, total)

            while (index < total) {
                setIndex(index)
                _phase.value = YoutubePhase.SPANISH
                delay(_wordDurationMs.value)

                _phase.value = YoutubePhase.CHINESE
                delay(_wordDurationMs.value)

                index++
            }
            setIndex(total)
            _phase.value = YoutubePhase.FINISHED
        }
    }

    /** Actualiza el índice del repaso activo y lo guarda en el teléfono. */
    private suspend fun setIndex(index: Int) {
        val current = _activeDeck.value ?: return
        val updated = current.copy(currentIndex = index)
        _activeDeck.value = updated
        _decks.value = _decks.value.map { if (it.videoId == updated.videoId) updated else it }
        appContext?.let { ctx ->
            withContext(Dispatchers.IO) { YoutubePracticeStore.save(ctx, updated) }
        }
    }
}
