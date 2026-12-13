package com.example.mandarinchat.ui.sentence

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mandarinchat.tts.TtsManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import com.example.mandarinchat.utils.PinyinUtils
import com.example.mandarinchat.utils.TextUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentencePracticeScreen(
    onBack: () -> Unit,
    viewModel: SentencePracticeViewModel = viewModel()
) {
    // "Atrás" del sistema vuelve al chat
    BackHandler { onBack() }

    val context = LocalContext.current
    val selectedLevel by viewModel.selectedLevel.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val currentSentence by viewModel.currentSentence.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val showText by viewModel.showText.collectAsStateWithLifecycle()
    val explanation by viewModel.explanation.collectAsStateWithLifecycle()
    val isLoadingExplanation by viewModel.isLoadingExplanation.collectAsStateWithLifecycle()
    val showExplanation by viewModel.showExplanation.collectAsStateWithLifecycle()
    
    // Inicializar TTS
    val ttsManager = remember {
        TtsManager(context)
    }
    
    var isTtsInitialized by remember { mutableStateOf(false) }
    var currentlySpeakingWordId by remember { mutableStateOf<String?>(null) }
    
    // Inicializar TTS al montar el composable
    LaunchedEffect(Unit) {
        ttsManager.initialize { success ->
            android.util.Log.d("SentencePracticeScreen", "TTS inicializado: $success")
            isTtsInitialized = success
        }
    }
    
    // Liberar TTS al desmontar
    DisposableEffect(Unit) {
        onDispose {
            ttsManager.release()
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Práctica de Frases") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Selector de nivel HSK
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Selecciona el nivel HSK",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    
                    HSKLevel.values().forEach { level ->
                        FilterChip(
                            selected = selectedLevel == level,
                            onClick = { viewModel.selectLevel(level) },
                            label = {
                                Column {
                                    Text(
                                        text = level.displayName,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = level.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            
            // Botón para generar frase
            Button(
                onClick = { viewModel.generateSentence(context) },
                enabled = selectedLevel != null && !isGenerating,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generando...")
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generar Nueva Frase")
                }
            }
            
            // Mensaje de error
            errorMessage?.let { error ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = error,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            
            // Frase generada
            currentSentence?.let { sentence ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Botón para escuchar
                        IconButton(
                            onClick = {
                                if (isTtsInitialized) {
                                    ttsManager.speak(sentence.chinese) {
                                        // Callback cuando termine de hablar
                                    }
                                } else {
                                    // Intentar inicializar si no está inicializado
                                    ttsManager.initialize { success ->
                                        if (success) {
                                            isTtsInitialized = true
                                            ttsManager.speak(sentence.chinese) {}
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.size(64.dp),
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            // Siempre habilitado, intentará inicializar si es necesario
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Escuchar",
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        
                        // Botones de acción
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Botón para mostrar/ocultar texto
                            OutlinedButton(
                                onClick = { viewModel.toggleShowText() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (showText) "Ocultar Texto" else "Mostrar Texto")
                            }
                            
                            // Botón de explicación
                            OutlinedButton(
                                onClick = { viewModel.requestExplanation() },
                                modifier = Modifier.weight(1f),
                                enabled = !isLoadingExplanation
                            ) {
                                if (isLoadingExplanation) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Cargando...")
                                } else {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = "Explicación",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (showExplanation) "Ocultar" else "Explicar")
                                }
                            }
                        }
                        
                        // Texto chino, pinyin y significado (solo visibles si showText es true)
                        if (showText) {
                            // Texto chino con palabras clickables y pinyin alineado
                            when {
                                TextUtils.isChinese(sentence.chinese) -> {
                                    val words = remember(sentence.chinese) {
                                        PinyinUtils.getWordsWithPinyin(sentence.chinese)
                                    }
                                    
                                    // Usar BoxWithConstraints para obtener el ancho real disponible
                                    BoxWithConstraints(
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val density = LocalDensity.current
                                        val maxAvailableWidth = with(density) {
                                            constraints.maxWidth.toDp() - 50.dp // Margen conservador para padding
                                        }
                                        
                                        // Calcular ancho estimado por carácter
                                        val estimatedCharWidth = 26.dp // Basado en fontSize 26.sp
                                        val paddingBetweenWords = 8.dp
                                        
                                        // Dividir palabras en filas basándose en caracteres, no en palabras
                                        val wordRows = remember(words, maxAvailableWidth, estimatedCharWidth) {
                                            if (words.isEmpty() || maxAvailableWidth <= 0.dp) {
                                                listOf(words)
                                            } else {
                                                val targetWidthValue = maxAvailableWidth.value * 0.9f // Usar 90% del ancho disponible
                                                val paddingBetweenWordsValue = paddingBetweenWords.value
                                                val estimatedCharWidthValue = estimatedCharWidth.value
                                                
                                                // Calcular aproximadamente cuántos caracteres caben
                                                val estimatedMaxCharsPerLine = ((targetWidthValue - paddingBetweenWordsValue) / (estimatedCharWidthValue + paddingBetweenWordsValue)).toInt()
                                                val maxCharsPerLine = maxOf(4, estimatedMaxCharsPerLine) // Mínimo 4 caracteres por línea
                                                
                                                val rows = mutableListOf<List<Pair<String, String>>>()
                                                var currentRow = mutableListOf<Pair<String, String>>()
                                                var currentCharCount = 0
                                                
                                                words.forEach { wordPair ->
                                                    val (word, _) = wordPair
                                                    
                                                    // Si agregar esta palabra excede el límite calculado
                                                    if (currentCharCount + word.length > maxCharsPerLine) {
                                                        // Si ya hay palabras en la fila, crear nueva línea
                                                        if (currentRow.isNotEmpty()) {
                                                            rows.add(currentRow)
                                                            currentRow = mutableListOf()
                                                            currentCharCount = 0
                                                        }
                                                        // Si la palabra sola es más larga que el límite, ponerla en su propia línea
                                                        // (esto evita que se corte)
                                                        if (word.length > maxCharsPerLine) {
                                                            // Si hay una fila actual, guardarla primero
                                                            if (currentRow.isNotEmpty()) {
                                                                rows.add(currentRow)
                                                                currentRow = mutableListOf()
                                                            }
                                                            // Poner la palabra larga en su propia línea
                                                            rows.add(listOf(wordPair))
                                                            currentCharCount = 0
                                                        } else {
                                                            // La palabra cabe en una nueva línea
                                                            currentRow.add(wordPair)
                                                            currentCharCount = word.length
                                                        }
                                                    } else {
                                                        // La palabra cabe en la línea actual
                                                        currentRow.add(wordPair)
                                                        currentCharCount += word.length
                                                    }
                                                }
                                                
                                                // Agregar la última fila
                                                if (currentRow.isNotEmpty()) {
                                                    rows.add(currentRow)
                                                }
                                                
                                                // Asegurar que siempre hay al menos una fila
                                                if (rows.isEmpty()) {
                                                    listOf(words)
                                                } else {
                                                    rows
                                                }
                                            }
                                        }
                                        
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            wordRows.forEach { rowWords ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    rowWords.forEachIndexed { wordIndex, wordPair ->
                                                        val (word, wordPinyin) = wordPair
                                                        val globalWordIndex = words.indexOf(wordPair)
                                                        val wordId = "word_$globalWordIndex"
                                                        val isWordSpeaking = currentlySpeakingWordId == wordId
                                                        
                                                        // Mostrar cada palabra como una unidad clickable
                                                        Column(
                                                            modifier = Modifier
                                                                .padding(horizontal = 4.dp)
                                                                .clickable(
                                                                    enabled = isTtsInitialized,
                                                                    onClick = {
                                                                        if (isTtsInitialized) {
                                                                            // Si esta palabra ya está sonando, detener
                                                                            if (isWordSpeaking) {
                                                                                ttsManager.stop()
                                                                                currentlySpeakingWordId = null
                                                                            } else {
                                                                                // Detener cualquier audio actual y reproducir esta palabra
                                                                                ttsManager.stop()
                                                                                currentlySpeakingWordId = wordId
                                                                                ttsManager.speak(word) {
                                                                                    currentlySpeakingWordId = null
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                ),
                                                            horizontalAlignment = Alignment.CenterHorizontally
                                                        ) {
                                                            // Caracteres chinos de la palabra en una fila
                                                            Row(
                                                                horizontalArrangement = Arrangement.Center,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                word.forEach { char ->
                                                                    Text(
                                                                        text = char.toString(),
                                                                        style = MaterialTheme.typography.headlineMedium.copy(
                                                                            fontSize = 26.sp
                                                                        ),
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = if (isWordSpeaking) {
                                                                            Color(0xFFFFEB3B) // Amarillo cuando está sonando
                                                                        } else {
                                                                            MaterialTheme.colorScheme.onSurface
                                                                        },
                                                                        textAlign = TextAlign.Center
                                                                    )
                                                                }
                                                            }
                                                            // Pinyin debajo de todos los caracteres de la palabra
                                                            Text(
                                                                text = wordPinyin,
                                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                                    fontSize = 14.sp
                                                                ),
                                                                fontWeight = FontWeight.Medium,
                                                                color = if (isWordSpeaking) {
                                                                    Color(0xFFFFEB3B) // Amarillo cuando está sonando
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                },
                                                                textAlign = TextAlign.Center
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    // Si no es chino, mostrar texto simple
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = sentence.chinese,
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                            
                            Divider()
                            
                            // Explicación (si está disponible y visible)
                            val currentExplanation = explanation
                            if (currentExplanation != null && showExplanation) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                                    )
                                ) {
                                    Text(
                                        text = parseMarkdownText(currentExplanation),
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.2
                                    )
                                }
                                Divider()
                            }
                            
                            // Significado
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Significado:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = sentence.meaning,
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Convierte texto con markdown básico (negritas con **) a AnnotatedString
 * Respeta saltos de línea y formatea negritas
 */
@Composable
fun parseMarkdownText(text: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        val textLength = text.length
        
        while (i < textLength) {
            when {
                // Manejar saltos de línea
                text[i] == '\n' -> {
                    append("\n")
                    i++
                }
                // Buscar negritas **texto**
                i < textLength - 1 && text[i] == '*' && text[i + 1] == '*' -> {
                    // Encontrar el cierre de negrita
                    var j = i + 2
                    var found = false
                    while (j < textLength - 1) {
                        if (text[j] == '*' && text[j + 1] == '*') {
                            // Texto en negrita encontrado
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
                        // No se encontró cierre, agregar como texto normal
                        append(text[i])
                        i++
                    }
                }
                else -> {
                    // Agregar carácter normal
                    append(text[i])
                    i++
                }
            }
        }
    }
}
