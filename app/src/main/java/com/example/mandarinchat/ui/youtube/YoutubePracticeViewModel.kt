package com.example.mandarinchat.ui.youtube

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandarinchat.data.YoutubePracticeDeck
import com.example.mandarinchat.tts.TtsManager
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private val _inspectedDeck = MutableStateFlow<YoutubePracticeDeck?>(null)
    val inspectedDeck: StateFlow<YoutubePracticeDeck?> = _inspectedDeck.asStateFlow()

    private val _activeDeck = MutableStateFlow<YoutubePracticeDeck?>(null)
    val activeDeck: StateFlow<YoutubePracticeDeck?> = _activeDeck.asStateFlow()

    private val _phase = MutableStateFlow(YoutubePhase.SPANISH)
    val phase: StateFlow<YoutubePhase> = _phase.asStateFlow()

    private val _wordDurationMs = MutableStateFlow(DEFAULT_WORD_DURATION_MS)
    val wordDurationMs: StateFlow<Long> = _wordDurationMs.asStateFlow()

    private var sessionJob: Job? = null
    private var appContext: Context? = null

    // Audio: la VM lo dispara en la transición exacta de cada fase
    private var tts: TtsManager? = null
    private var pendingSpeech: Job? = null

    private val saveMutex = Mutex()
    private var latestToSave: YoutubePracticeDeck? = null

    fun attachTts(manager: TtsManager) {
        tts = manager
    }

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
        if (deck.items.none { !it.excluded }) {
            _errorMessage.value = "No hay palabras seleccionadas en este repaso"
            return
        }
        // Un repaso ya terminado se vuelve a empezar desde el principio
        val start = if (deck.currentIndex >= deck.items.size) 0 else deck.currentIndex
        _activeDeck.value = deck.copy(currentIndex = start)
        startLoop()
    }

    // ---- Vista de detalle: ver palabras y marcar/desmarcar ----

    fun inspectDeck(deck: YoutubePracticeDeck) {
        _inspectedDeck.value = deck
    }

    fun closeInspection() {
        _inspectedDeck.value = null
    }

    fun setItemExcluded(index: Int, excluded: Boolean) {
        val deck = _inspectedDeck.value ?: return
        if (index !in deck.items.indices) return
        val items = deck.items.toMutableList()
        items[index] = items[index].copy(excluded = excluded)
        persistInspected(deck.copy(items = items))
    }

    fun setAllExcluded(excluded: Boolean) {
        val deck = _inspectedDeck.value ?: return
        persistInspected(deck.copy(items = deck.items.map { it.copy(excluded = excluded) }))
    }

    /**
     * Marca o desmarca todas las palabras de un grupo de dificultad.
     * [hskLevel] = 1..6 para HSK, o null para las palabras fuera de HSK.
     */
    fun setGroupExcluded(hskLevel: Int?, excluded: Boolean) {
        val deck = _inspectedDeck.value ?: return
        persistInspected(
            deck.copy(items = deck.items.map {
                if (it.hskLevel == hskLevel) it.copy(excluded = excluded) else it
            })
        )
    }

    /** Empieza (o continúa) el repaso que se está viendo con las palabras marcadas. */
    fun startInspected() {
        val deck = _inspectedDeck.value ?: return
        if (deck.items.none { !it.excluded }) {
            _errorMessage.value = "Marca al menos una palabra para repasar"
            return
        }
        _inspectedDeck.value = null
        openDeck(deck)
    }

    private fun persistInspected(updated: YoutubePracticeDeck) {
        _inspectedDeck.value = updated
        _decks.value = _decks.value.map { if (it.videoId == updated.videoId) updated else it }
        persist(updated)
    }

    fun pause() {
        sessionJob?.cancel()
        sessionJob = null
        stopSpeech()
        if (_activeDeck.value != null) _phase.value = YoutubePhase.PAUSED
    }

    /** Al reanudar, la palabra actual empieza de nuevo por la fase en español. */
    fun resume() {
        if (_activeDeck.value != null) startLoop()
    }

    fun exitSession(context: Context) {
        sessionJob?.cancel()
        sessionJob = null
        stopSpeech()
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
     * Cada palabra marcada: 1) significado en español durante T/2 ms,
     * 2) palabra en chino + pinyin + significado durante T ms (con TTS al empezar).
     * Total por palabra: 1,5T. Las palabras desmarcadas se saltan.
     */
    private fun startLoop(from: Int? = null) {
        sessionJob?.cancel()
        stopSpeech()
        sessionJob = viewModelScope.launch {
            val deck = _activeDeck.value ?: return@launch
            val total = deck.items.size
            var index = (from ?: deck.currentIndex).coerceIn(0, total)

            while (index < total) {
                if (deck.items[index].excluded) {
                    index++
                    continue
                }
                val chinese = deck.items[index].chinese

                // Orden fijo: primero la fase y luego la palabra, para que nunca
                // coexistan una palabra nueva con la fase anterior.
                _phase.value = YoutubePhase.SPANISH
                updateIndex(index)
                tts?.prepare(chinese)
                delay(_wordDurationMs.value / 2)

                // El audio sale SOLO aquí, en la transición a la fase en chino
                _phase.value = YoutubePhase.CHINESE
                pendingSpeech = tts?.speakPrepared(chinese)
                delay(_wordDurationMs.value)

                stopSpeech()
                index++
            }
            stopSpeech()
            _phase.value = YoutubePhase.FINISHED
            updateIndex(total)
        }
    }

    /** Cancela la reproducción pendiente y para el audio. */
    private fun stopSpeech() {
        pendingSpeech?.cancel()
        pendingSpeech = null
        tts?.stop()
    }

    /**
     * Avanza (+1) o retrocede (-1) a la palabra marcada siguiente/anterior.
     * Si el repaso estaba pausado, se queda pausado en la nueva palabra.
     * Avanzar desde la última palabra termina el repaso; retroceder sin anteriores reinicia la actual.
     */
    fun moveWord(step: Int) {
        val deck = _activeDeck.value ?: return
        val items = deck.items
        val current = deck.currentIndex
        val wasPaused = _phase.value == YoutubePhase.PAUSED

        sessionJob?.cancel()
        sessionJob = null
        stopSpeech()

        var target = current + step
        while (target in items.indices && items[target].excluded) target += step

        when {
            target in items.indices -> {
                if (wasPaused) {
                    _phase.value = YoutubePhase.PAUSED
                    updateIndex(target)
                } else {
                    startLoop(target)
                }
            }
            step > 0 -> {
                _phase.value = YoutubePhase.FINISHED
                updateIndex(items.size)
            }
            else -> {
                if (wasPaused) _phase.value = YoutubePhase.PAUSED else startLoop(current)
            }
        }
    }

    /** Actualiza el índice del repaso activo (en memoria, de forma síncrona) y lo guarda. */
    private fun updateIndex(index: Int) {
        val current = _activeDeck.value ?: return
        val updated = current.copy(currentIndex = index)
        _activeDeck.value = updated
        _decks.value = _decks.value.map { if (it.videoId == updated.videoId) updated else it }
        persist(updated)
    }

    /**
     * Guarda el repaso en segundo plano. Las escrituras van en serie y siempre se
     * escribe la versión más reciente, así no se pisan entre sí.
     */
    private fun persist(deck: YoutubePracticeDeck) {
        val ctx = appContext ?: return
        latestToSave = deck
        viewModelScope.launch {
            saveMutex.withLock {
                val toSave = latestToSave ?: return@withLock
                withContext(Dispatchers.IO) { YoutubePracticeStore.save(ctx, toSave) }
            }
        }
    }
}
