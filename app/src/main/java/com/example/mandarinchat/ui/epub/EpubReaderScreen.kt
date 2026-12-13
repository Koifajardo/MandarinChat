package com.example.mandarinchat.ui.epub

import androidx.activity.compose.BackHandler

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.mandarinchat.data.Message
import com.example.mandarinchat.data.Sentence
import com.example.mandarinchat.tts.TtsManager
import com.example.mandarinchat.ui.chat.SentenceBubble
import com.example.mandarinchat.ui.chat.ChatViewModel
import com.example.mandarinchat.utils.TextUtils
import com.example.mandarinchat.utils.PinyinUtils
import com.example.mandarinchat.preferences.FontSizePreferences
import com.example.mandarinchat.preferences.LineWidthPreferences
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpubReaderScreen(
    onBack: () -> Unit,
    viewModel: EpubReaderViewModel = viewModel()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // "Atrás" del sistema vuelve al chat
    BackHandler { onBack() }
    val currentBook by viewModel.currentBook.collectAsStateWithLifecycle()
    val bookProgress by viewModel.bookProgress.collectAsStateWithLifecycle()
    val currentPage by viewModel.currentPage.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isTranslating by viewModel.isTranslating.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val translatedMessages by viewModel.translatedMessages.collectAsStateWithLifecycle()
    val currentSentenceIndex by viewModel.currentSentenceIndex.collectAsStateWithLifecycle()
    val allSentences by viewModel.allSentences.collectAsStateWithLifecycle()
    
    // Inicializar TTS
    val ttsManager = remember { TtsManager(context) }
    var isTtsInitialized by remember { mutableStateOf(false) }
    var currentlySpeakingId by remember { mutableStateOf<String?>(null) }
    
    // Lista de mensajes traducidos - definir antes de usarlo en LaunchedEffect
    val listState = rememberLazyListState()
    
    // Cargar progreso guardado al iniciar
    LaunchedEffect(Unit) {
        viewModel.loadSavedProgress(context)
        ttsManager.initialize { success ->
            isTtsInitialized = success
        }
    }
    
    DisposableEffect(Unit) {
        onDispose {
            ttsManager.release()
        }
    }
    
    // Scroll automático al final cuando se cargan o restauran frases
    LaunchedEffect(translatedMessages.size) {
        if (translatedMessages.isNotEmpty() && !isTranslating) {
            // Esperar un momento para que se rendericen los items
            delay(100)
            // Hacer scroll al final de la lista
            listState.animateScrollToItem(
                index = translatedMessages.size - 1,
                scrollOffset = 0
            )
        }
    }
    
    // Selector de archivo EPUB
    val epubLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            // Obtener la ruta real del archivo usando ContentResolver
            try {
                val inputStream = context.contentResolver.openInputStream(it)
                if (inputStream != null) {
                    // Crear un archivo temporal para el EPUB
                    val tempFile = java.io.File(context.cacheDir, "temp_epub_${System.currentTimeMillis()}.epub")
                    tempFile.outputStream().use { output ->
                        inputStream.copyTo(output)
                    }
                    viewModel.loadEpub(context, tempFile.absolutePath)
                }
            } catch (e: Exception) {
                android.util.Log.e("EpubReaderScreen", "Error loading EPUB", e)
            }
        }
    }
    
    // ViewModel temporal para SentenceBubble (necesita ChatViewModel)
    val chatViewModel = remember { ChatViewModel() }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        text = bookProgress?.bookTitle ?: "Lector de EPUB"
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (currentBook == null) {
                        IconButton(
                            onClick = { epubLauncher.launch("application/epub+zip") }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Cargar EPUB")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Información del libro y controles
            if (currentBook != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Información de página
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Página $currentPage",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            
                            // Botones de navegación de página
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { 
                                        if (currentPage > 1) {
                                            viewModel.loadPage(context, currentPage - 1)
                                        }
                                    },
                                    enabled = currentPage > 1 && !isLoading
                                ) {
                                    Text("← Anterior")
                                }
                                
                                OutlinedButton(
                                    onClick = { 
                                        viewModel.loadPage(context, currentPage + 1)
                                    },
                                    enabled = !isLoading
                                ) {
                                    Text("Siguiente →")
                                }
                            }
                        }
                        
                        // Información de frases
                        Text(
                            text = "Frases cargadas: $currentSentenceIndex / ${allSentences.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            
            // Mensaje de error
            error?.let { errorMessage ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = errorMessage,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            
            if (currentBook == null) {
                // Estado vacío - mostrar botón para cargar EPUB
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Carga un archivo EPUB para comenzar",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { epubLauncher.launch("application/epub+zip") }
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Seleccionar EPUB")
                        }
                    }
                }
            } else if (isLoading || (translatedMessages.isEmpty() && isTranslating)) {
                // Mostrar indicador de carga cuando se está cargando una página o traduciendo las primeras frases
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            strokeWidth = 4.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isLoading) "Cargando página..." else "Traduciendo frases...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (translatedMessages.isEmpty()) {
                // No hay mensajes traducidos aún
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Haz clic en 'Cargar siguientes 4 frases' para comenzar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(translatedMessages) { messageIndex, message ->
                        // Mostrar mensaje original en español (pequeño, arriba)
                        if (message.originalUserMessage != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = message.originalUserMessage,
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        
                        // Mostrar frases traducidas
                        if (message.sentences.isNotEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                message.sentences.forEachIndexed { sentenceIndex, sentence ->
                                    SentenceBubble(
                                        sentence = sentence,
                                        messageIndex = messageIndex,
                                        sentenceIndex = sentenceIndex,
                                        isUser = false,
                                        viewModel = chatViewModel,
                                        ttsManager = ttsManager,
                                        isTtsInitialized = isTtsInitialized,
                                        currentlySpeakingId = currentlySpeakingId,
                                        onSpeakingChanged = { id ->
                                            currentlySpeakingId = id
                                        },
                                        onShowTtsHelp = {}
                                    )
                                }
                            }
                        }
                    }
                    
                    // Mostrar indicador de carga mientras se traducen las frases
                    if (isTranslating) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 3.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Text(
                                        text = "Traduciendo frases...",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    
                    // Botón para cargar más frases al final de la lista
                    if (currentSentenceIndex < allSentences.size && !isTranslating) {
                        item {
                            Button(
                                onClick = { 
                                    coroutineScope.launch {
                                        viewModel.loadNextSentences(context)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                enabled = !isTranslating && !isLoading
                            ) {
                                Text("Cargar siguientes 4 frases")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun parseMarkdownText(text: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        val textLength = text.length

        while (i < textLength) {
            when {
                // Handle newlines
                text[i] == '\n' -> {
                    append("\n")
                    i++
                }
                // Look for bold **text**
                i < textLength - 1 && text[i] == '*' && text[i + 1] == '*' -> {
                    // Find the closing bold
                    var j = i + 2
                    var found = false
                    while (j < textLength - 1) {
                        if (text[j] == '*' && text[j + 1] == '*') {
                            // Bold text found
                            val boldText = text.substring(i + 2, j)
                            withStyle(style = SpanStyle(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.2.sp
                            )) {
                                append(boldText)
                            }
                            i = j + 2
                            found = true
                            break
                        }
                        j++
                    }
                    if (!found) {
                        // No closing found, add as normal text
                        append(text[i])
                        i++
                    }
                }
                else -> {
                    // Add normal character
                    append(text[i])
                    i++
                }
            }
        }
    }
}
