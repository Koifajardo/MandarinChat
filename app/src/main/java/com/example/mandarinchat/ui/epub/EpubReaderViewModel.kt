package com.example.mandarinchat.ui.epub

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandarinchat.api.ApiClient
import com.example.mandarinchat.api.ApiConfig
import com.example.mandarinchat.api.ChatMessage as ApiChatMessage
import com.example.mandarinchat.data.BookProgress
import com.example.mandarinchat.data.Message
import com.example.mandarinchat.data.Sentence
import com.example.mandarinchat.preferences.BookProgressPreferences
import com.example.mandarinchat.utils.TextUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import retrofit2.HttpException
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.example.mandarinchat.data.PageProgress

data class EpubBook(
    val title: String,
    val pages: List<String> // Lista de contenido HTML de cada página
)

class EpubReaderViewModel : ViewModel() {
    private val apiService = ApiClient.deepSeekApiService
    private val gson = Gson()
    
    private val _currentBook = MutableStateFlow<EpubBook?>(null)
    val currentBook: StateFlow<EpubBook?> = _currentBook.asStateFlow()
    
    private val _bookProgress = MutableStateFlow<BookProgress?>(null)
    val bookProgress: StateFlow<BookProgress?> = _bookProgress.asStateFlow()
    
    private val _currentPage = MutableStateFlow<Int>(1)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()
    
    private val _allSentences = MutableStateFlow<List<String>>(emptyList())
    val allSentences: StateFlow<List<String>> = _allSentences.asStateFlow()
    
    private val _currentSentences = MutableStateFlow<List<Sentence>>(emptyList())
    val currentSentences: StateFlow<List<Sentence>> = _currentSentences.asStateFlow()
    
    private val _currentSentenceIndex = MutableStateFlow<Int>(0)
    val currentSentenceIndex: StateFlow<Int> = _currentSentenceIndex.asStateFlow()
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()
    
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    
    private val _translatedMessages = MutableStateFlow<List<Message>>(emptyList())
    val translatedMessages: StateFlow<List<Message>> = _translatedMessages.asStateFlow()
    
    // Caché de progreso por página (en memoria para acceso rápido)
    private val pagesProgressCache = mutableMapOf<Int, PageProgress>()
    
    companion object {
        private const val SENTENCES_PER_BATCH = 4
        private const val EXPLANATION_SYSTEM_PROMPT = 
            "Eres un experto en enseñanza de chino mandarín. Explicas textos en chino en español, incluyendo siempre el pinyin (pronunciación) de las palabras en el desglose. El pinyin siempre debe ir en negrita."
        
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
    }
    
    // Caché de explicaciones por frase
    private val explanationCache = mutableMapOf<String, String>()
    
    /**
     * Carga un archivo EPUB desde una ruta
     */
    fun loadEpub(context: Context, filePath: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            
            try {
                withContext(Dispatchers.IO) {
                    val book = readEpubFile(filePath)
                    
                    withContext(Dispatchers.Main) {
                        _currentBook.value = book
                        
                        // Guardar progreso inicial
                        val progress = BookProgress(
                            bookPath = filePath,
                            bookTitle = book.title,
                            currentPage = 1,
                            currentSentenceIndex = 0,
                            translatedMessagesJson = null,
                            pagesProgressJson = null
                        )
                        _bookProgress.value = progress
                        BookProgressPreferences.saveBookProgress(context, progress)
                        
                        // Limpiar caché de páginas al cargar un nuevo libro
                        pagesProgressCache.clear()
                        
                        // Cargar página 1 por defecto (sin restaurar, es nueva carga)
                        loadPage(context, 1, restoreFromProgress = false)
                    }
                }
            } catch (e: Exception) {
                _error.value = "Error al cargar EPUB: ${e.message}"
                android.util.Log.e("EpubReaderViewModel", "Error loading EPUB", e)
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    /**
     * Lee un archivo EPUB manualmente (EPUB es un ZIP con HTML)
     */
    private fun readEpubFile(filePath: String): EpubBook {
        val file = java.io.File(filePath)
        if (!file.exists()) {
            throw IOException("El archivo no existe: $filePath")
        }
        
        val pages = mutableListOf<String>()
        var title = "Libro sin título"
        
        ZipArchiveInputStream(FileInputStream(file).buffered()).use { zip ->
            val opfFiles = mutableListOf<String>()
            val htmlFiles = mutableListOf<String>()
            
            var entry: ZipArchiveEntry? = zip.nextEntry as? ZipArchiveEntry
            while (entry != null) {
                val name = entry.name
                
                // Buscar el archivo OPF que contiene el índice
                if (name.endsWith(".opf")) {
                    opfFiles.add(name)
                }
                
                // Buscar archivos HTML/XHTML
                if (name.endsWith(".html") || name.endsWith(".xhtml") || name.endsWith(".htm")) {
                    htmlFiles.add(name)
                }
                
                entry = zip.nextEntry as? ZipArchiveEntry
            }
            
            // Leer el archivo OPF para obtener el título y el orden de las páginas
            if (opfFiles.isNotEmpty()) {
                ZipArchiveInputStream(FileInputStream(file).buffered()).use { zip2 ->
                    var entry2: ZipArchiveEntry? = zip2.nextEntry as? ZipArchiveEntry
                    while (entry2 != null) {
                        if (entry2.name.endsWith(".opf")) {
                            val content = zip2.readBytes().toString(Charsets.UTF_8)
                            // Extraer título
                            val titleMatch = Regex("<dc:title[^>]*>([^<]+)</dc:title>", RegexOption.IGNORE_CASE).find(content)
                            if (titleMatch != null) {
                                title = titleMatch.groupValues[1].trim()
                            }
                            // Extraer referencias a archivos HTML en orden
                            val itemRefs = Regex("<itemref[^>]*idref=\"([^\"]+)\"").findAll(content)
                            val orderedIds = itemRefs.map { it.groupValues[1] }.toList()
                            
                            // Mapear IDs a archivos
                            val idToFile = mutableMapOf<String, String>()
                            Regex("<item[^>]*id=\"([^\"]+)\"[^>]*href=\"([^\"]+)\"").findAll(content).forEach {
                                idToFile[it.groupValues[1]] = it.groupValues[2]
                            }
                            
                            // Ordenar archivos según el OPF
                            val orderedFiles = orderedIds.mapNotNull { id ->
                                idToFile[id]?.let { file ->
                                    // Resolver ruta relativa
                                    val opfDir = entry2.name.substringBeforeLast("/")
                                    if (opfDir.isNotEmpty()) {
                                        "$opfDir/$file"
                                    } else {
                                        file
                                    }
                                }
                            }
                            
                            // Leer archivos HTML en orden
                            ZipArchiveInputStream(FileInputStream(file).buffered()).use { zip3 ->
                                var entry3: ZipArchiveEntry? = zip3.nextEntry as? ZipArchiveEntry
                                while (entry3 != null) {
                                    if (orderedFiles.contains(entry3.name) || 
                                        (orderedFiles.isEmpty() && (entry3.name.endsWith(".html") || entry3.name.endsWith(".xhtml")))) {
                                        val htmlContent = zip3.readBytes().toString(Charsets.UTF_8)
                                        pages.add(htmlContent)
                                    }
                                    entry3 = zip3.nextEntry as? ZipArchiveEntry
                                }
                            }
                            
                            break
                        }
                        entry2 = zip2.nextEntry as? ZipArchiveEntry
                    }
                }
            }
            
            // Si no se encontró OPF, leer todos los HTML en orden alfabético
            if (pages.isEmpty() && htmlFiles.isNotEmpty()) {
                ZipArchiveInputStream(FileInputStream(file).buffered()).use { zip3 ->
                    var entry3: ZipArchiveEntry? = zip3.nextEntry as? ZipArchiveEntry
                    while (entry3 != null) {
                        if (htmlFiles.contains(entry3.name)) {
                            val htmlContent = zip3.readBytes().toString(Charsets.UTF_8)
                            pages.add(htmlContent)
                        }
                        entry3 = zip3.nextEntry as? ZipArchiveEntry
                    }
                }
            }
        }
        
        return EpubBook(title = title, pages = pages)
    }
    
    /**
     * Carga el progreso guardado
     */
    fun loadSavedProgress(context: Context) {
        val progress = BookProgressPreferences.getBookProgress(context)
        if (progress != null) {
            _bookProgress.value = progress
            _currentPage.value = progress.currentPage
            _currentSentenceIndex.value = progress.currentSentenceIndex
            
            // Cargar el progreso de todas las páginas
            loadAllPagesProgress(progress)
            
            // Intentar cargar el libro si existe
            try {
                val file = java.io.File(progress.bookPath)
                if (file.exists()) {
                    val book = readEpubFile(progress.bookPath)
                    _currentBook.value = book
                    
                    // Cargar la página guardada y restaurar frases
                    loadPage(context, progress.currentPage, restoreFromProgress = true)
                } else {
                    _error.value = "El archivo del libro guardado no existe"
                }
            } catch (e: Exception) {
                android.util.Log.e("EpubReaderViewModel", "Error loading saved book", e)
                _error.value = "No se pudo cargar el libro guardado: ${e.message}"
            }
        }
    }
    
    /**
     * Guarda el progreso de la página actual en el caché
     */
    private fun saveCurrentPageProgress(context: Context) {
        val currentPageNum = _currentPage.value
        val currentIndex = _currentSentenceIndex.value
        val messages = _translatedMessages.value
        
        if (messages.isNotEmpty()) {
            val pageProgress = PageProgress(
                pageNumber = currentPageNum,
                sentenceIndex = currentIndex,
                translatedMessagesJson = gson.toJson(messages)
            )
            pagesProgressCache[currentPageNum] = pageProgress
            saveAllPagesProgress(context)
        }
    }
    
    /**
     * Guarda todo el progreso de todas las páginas en BookProgress
     */
    private fun saveAllPagesProgress(context: Context) {
        val book = _currentBook.value ?: return
        val progress = _bookProgress.value ?: return
        
        val pagesProgressMap = pagesProgressCache.toMap()
        val pagesProgressJson = if (pagesProgressMap.isNotEmpty()) {
            gson.toJson(pagesProgressMap)
        } else null
        
        val updatedProgress = progress.copy(
            currentPage = _currentPage.value,
            currentSentenceIndex = _currentSentenceIndex.value,
            translatedMessagesJson = if (_translatedMessages.value.isNotEmpty()) {
                gson.toJson(_translatedMessages.value)
            } else null,
            pagesProgressJson = pagesProgressJson
        )
        _bookProgress.value = updatedProgress
        BookProgressPreferences.saveBookProgress(context, updatedProgress)
    }
    
    /**
     * Carga el progreso de todas las páginas desde BookProgress
     */
    private fun loadAllPagesProgress(progress: BookProgress) {
        if (progress.pagesProgressJson != null) {
            try {
                val type = object : TypeToken<Map<Int, PageProgress>>() {}.type
                val loadedPages = gson.fromJson<Map<Int, PageProgress>>(
                    progress.pagesProgressJson,
                    type
                )
                pagesProgressCache.clear()
                pagesProgressCache.putAll(loadedPages)
                android.util.Log.d("EpubReaderViewModel", "Cargado progreso de ${loadedPages.size} páginas")
            } catch (e: Exception) {
                android.util.Log.e("EpubReaderViewModel", "Error cargando progreso de páginas", e)
            }
        }
    }
    
    /**
     * Carga una página específica del libro
     * @param restoreFromProgress Si es true, intenta restaurar las frases traducidas desde el progreso guardado
     */
    fun loadPage(context: Context, pageNumber: Int, restoreFromProgress: Boolean = false) {
        val book = _currentBook.value ?: return
        
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            
            try {
                // Guardar el progreso de la página actual antes de cambiar
                val previousPage = _currentPage.value
                if (previousPage != pageNumber && _translatedMessages.value.isNotEmpty()) {
                    saveCurrentPageProgress(context)
                }
                
                withContext(Dispatchers.IO) {
                    // Obtener el contenido de la página
                    if (pageNumber < 1 || pageNumber > book.pages.size) {
                        throw IllegalArgumentException("Página $pageNumber fuera de rango (1-${book.pages.size})")
                    }
                    
                    val htmlContent = book.pages[pageNumber - 1]
                    
                    // Extraer texto del HTML
                    val doc = Jsoup.parse(htmlContent)
                    val text = doc.body().text()
                    
                    // Dividir en frases
                    val sentences = TextUtils.splitIntoSentences(text)
                    
                    withContext(Dispatchers.Main) {
                        _allSentences.value = sentences
                        _currentPage.value = pageNumber
                        
                        // Verificar si hay progreso guardado para esta página
                        val pageProgress = pagesProgressCache[pageNumber]
                        
                        if (pageProgress != null) {
                            // Restaurar desde el caché
                            try {
                                val type = object : TypeToken<List<Message>>() {}.type
                                val restoredMessages = gson.fromJson<List<Message>>(
                                    pageProgress.translatedMessagesJson,
                                    type
                                )
                                _translatedMessages.value = restoredMessages
                                _currentSentenceIndex.value = pageProgress.sentenceIndex
                                
                                val restoredSentences = restoredMessages.flatMap { it.sentences }
                                _currentSentences.value = restoredSentences
                                
                                android.util.Log.d("EpubReaderViewModel", "Restauradas ${restoredMessages.size} frases de página $pageNumber, índice: ${pageProgress.sentenceIndex}")
                                
                                // Actualizar progreso sin cambiar el índice (ya está correcto)
                                val progress = _bookProgress.value?.copy(
                                    currentPage = pageNumber,
                                    currentSentenceIndex = pageProgress.sentenceIndex,
                                    translatedMessagesJson = pageProgress.translatedMessagesJson
                                ) ?: BookProgress(
                                    bookPath = "",
                                    bookTitle = book.title,
                                    currentPage = pageNumber,
                                    currentSentenceIndex = pageProgress.sentenceIndex,
                                    translatedMessagesJson = pageProgress.translatedMessagesJson,
                                    pagesProgressJson = if (pagesProgressCache.isNotEmpty()) {
                                        gson.toJson(pagesProgressCache.toMap())
                                    } else null
                                )
                                _bookProgress.value = progress
                                BookProgressPreferences.saveBookProgress(context, progress)
                            } catch (e: Exception) {
                                android.util.Log.e("EpubReaderViewModel", "Error restaurando frases de página", e)
                                // Si falla, empezar desde cero
                                _currentSentenceIndex.value = 0
                                _currentSentences.value = emptyList()
                                _translatedMessages.value = emptyList()
                                loadNextSentences(context)
                                _isLoading.value = false
                                return@withContext
                            }
                        } else if (restoreFromProgress) {
                            // Intentar restaurar desde BookProgress (compatibilidad con versión anterior)
                            val progress = _bookProgress.value
                            if (progress != null && progress.translatedMessagesJson != null && progress.currentPage == pageNumber) {
                                try {
                                    val type = object : TypeToken<List<Message>>() {}.type
                                    val restoredMessages = gson.fromJson<List<Message>>(
                                        progress.translatedMessagesJson,
                                        type
                                    )
                                    _translatedMessages.value = restoredMessages
                                    _currentSentenceIndex.value = progress.currentSentenceIndex
                                    
                                    val restoredSentences = restoredMessages.flatMap { it.sentences }
                                    _currentSentences.value = restoredSentences
                                    
                                    android.util.Log.d("EpubReaderViewModel", "Restauradas ${restoredMessages.size} frases traducidas, índice: ${progress.currentSentenceIndex}")
                                    
                                    // Guardar en el caché para futuras restauraciones
                                    val pageProgress = PageProgress(
                                        pageNumber = pageNumber,
                                        sentenceIndex = progress.currentSentenceIndex,
                                        translatedMessagesJson = progress.translatedMessagesJson
                                    )
                                    pagesProgressCache[pageNumber] = pageProgress
                                    saveAllPagesProgress(context)
                                } catch (e: Exception) {
                                    android.util.Log.e("EpubReaderViewModel", "Error restaurando frases", e)
                                    _currentSentenceIndex.value = 0
                                    _currentSentences.value = emptyList()
                                    _translatedMessages.value = emptyList()
                                    loadNextSentences(context)
                                    _isLoading.value = false
                                    return@withContext
                                }
                            } else {
                                _currentSentenceIndex.value = 0
                                _currentSentences.value = emptyList()
                                _translatedMessages.value = emptyList()
                                loadNextSentences(context)
                                _isLoading.value = false
                                return@withContext
                            }
                        } else {
                            // Nueva página sin progreso guardado, empezar desde cero
                            _currentSentenceIndex.value = 0
                            _currentSentences.value = emptyList()
                            _translatedMessages.value = emptyList()
                            
                            // Cargar las primeras frases y mantener isLoading hasta que termine
                            loadNextSentences(context)
                            // Una vez que termine la traducción, poner isLoading en false
                            _isLoading.value = false
                            return@withContext
                        }
                        
                        // Si llegamos aquí, la página se restauró correctamente o no necesita traducción
                        _isLoading.value = false
                    }
                }
            } catch (e: Exception) {
                _error.value = "Error al cargar página: ${e.message}"
                android.util.Log.e("EpubReaderViewModel", "Error loading page", e)
                _isLoading.value = false
            }
        }
    }
    
    /**
     * Carga las siguientes 4 frases y las traduce
     */
    suspend fun loadNextSentences(context: Context) {
        val allSentences = _allSentences.value
        val currentIndex = _currentSentenceIndex.value
        
        if (currentIndex >= allSentences.size) {
            _error.value = "No hay más frases en esta página"
            return
        }
        
        try {
            _isTranslating.value = true
            _error.value = null
            
            // Obtener las siguientes 4 frases
            val nextSentences = allSentences.subList(
                currentIndex,
                minOf(currentIndex + SENTENCES_PER_BATCH, allSentences.size)
            )
            
            // Crear objetos Sentence
            val sentenceObjects = nextSentences.map { text ->
                Sentence(text = text.trim())
            }
            
            // Agregar a las frases actuales
            _currentSentences.value = _currentSentences.value + sentenceObjects
            
            // Traducir cada frase al chino
            val translatedTexts = mutableListOf<String>()
            for (sentence in nextSentences) {
                val translated = translateToChinese(sentence.trim())
                translatedTexts.add(translated)
            }
            
            // Crear mensajes traducidos
            val translatedMessages = translatedTexts.mapIndexed { index, translatedText ->
                val originalSentence = nextSentences[index]
                val sentences = TextUtils.splitIntoSentences(translatedText).map { text ->
                    Sentence(text = text.trim())
                }
                
                Message(
                    text = translatedText,
                    isUser = false,
                    originalUserMessage = originalSentence,
                    sentences = sentences
                )
            }
            
            _translatedMessages.value = _translatedMessages.value + translatedMessages
            
            // Actualizar índice
            val newIndex = currentIndex + nextSentences.size
            _currentSentenceIndex.value = newIndex
            
            // Guardar el progreso de la página actual
            saveCurrentPageProgress(context)
            
        } catch (e: Exception) {
            _error.value = "Error al traducir: ${e.message}"
            android.util.Log.e("EpubReaderViewModel", "Error translating", e)
        } finally {
            _isTranslating.value = false
        }
    }
    
    /**
     * Traduce un texto al chino mandarín
     */
    private suspend fun translateToChinese(text: String): String {
        return withContext(Dispatchers.IO) {
            try {
                val response = apiService.sendMessage(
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
                
                if (response.choices.isNotEmpty()) {
                    response.choices[0].message.content
                } else {
                    text // Si falla, devolver el texto original
                }
            } catch (e: Exception) {
                android.util.Log.e("EpubReaderViewModel", "Translation error", e)
                text // Si falla, devolver el texto original
            }
        }
    }
    
    /**
     * Solicita explicación para una frase específica
     */
    fun requestSentenceExplanation(messageIndex: Int, sentenceIndex: Int) {
        val messages = _translatedMessages.value
        if (messageIndex >= messages.size) return
        
        val message = messages[messageIndex]
        if (sentenceIndex >= message.sentences.size) return
        
        val sentence = message.sentences[sentenceIndex]
        val sentenceText = sentence.text
        
        // Verificar caché
        if (explanationCache.containsKey(sentenceText)) {
            updateSentenceExplanation(messageIndex, sentenceIndex, explanationCache[sentenceText]!!)
            toggleExplanationVisibility(messageIndex, sentenceIndex, true)
            return
        }
        
        updateSentenceLoadingState(messageIndex, sentenceIndex, true)
        
        viewModelScope.launch {
            try {
                val explanationPrompt = EXPLANATION_PROMPT_TEMPLATE.format(sentenceText)
                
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
                
                if (response.choices.isNotEmpty()) {
                    val explanation = response.choices[0].message.content.trim()
                    if (explanation.isNotEmpty()) {
                        explanationCache[sentenceText] = explanation
                        updateSentenceExplanation(messageIndex, sentenceIndex, explanation)
                        toggleExplanationVisibility(messageIndex, sentenceIndex, true)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("EpubReaderViewModel", "Error getting explanation", e)
            } finally {
                updateSentenceLoadingState(messageIndex, sentenceIndex, false)
            }
        }
    }
    
    private fun updateSentenceExplanation(messageIndex: Int, sentenceIndex: Int, explanation: String) {
        val messages = _translatedMessages.value.toMutableList()
        if (messageIndex < messages.size) {
            val message = messages[messageIndex]
            val sentences = message.sentences.toMutableList()
            if (sentenceIndex < sentences.size) {
                sentences[sentenceIndex] = sentences[sentenceIndex].copy(
                    explanation = explanation,
                    explanationError = null
                )
                messages[messageIndex] = message.copy(sentences = sentences)
                _translatedMessages.value = messages
            }
        }
    }
    
    private fun updateSentenceLoadingState(messageIndex: Int, sentenceIndex: Int, isLoading: Boolean) {
        val messages = _translatedMessages.value.toMutableList()
        if (messageIndex < messages.size) {
            val message = messages[messageIndex]
            val sentences = message.sentences.toMutableList()
            if (sentenceIndex < sentences.size) {
                sentences[sentenceIndex] = sentences[sentenceIndex].copy(isLoadingExplanation = isLoading)
                messages[messageIndex] = message.copy(sentences = sentences)
                _translatedMessages.value = messages
            }
        }
    }
    
    fun toggleExplanationVisibility(messageIndex: Int, sentenceIndex: Int, visible: Boolean? = null) {
        val messages = _translatedMessages.value.toMutableList()
        if (messageIndex < messages.size) {
            val message = messages[messageIndex]
            val sentences = message.sentences.toMutableList()
            if (sentenceIndex < sentences.size) {
                val currentVisibility = sentences[sentenceIndex].isExplanationVisible
                val newVisibility = visible ?: !currentVisibility
                sentences[sentenceIndex] = sentences[sentenceIndex].copy(
                    isExplanationVisible = newVisibility
                )
                messages[messageIndex] = message.copy(sentences = sentences)
                _translatedMessages.value = messages
            }
        }
    }
    
    fun clearError() {
        _error.value = null
    }
}
