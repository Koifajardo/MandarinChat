package com.example.mandarinchat.ui.kanji

import androidx.activity.compose.BackHandler

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mandarinchat.data.KanjiCard
import com.example.mandarinchat.data.CardReviewResult
import com.example.mandarinchat.tts.TtsManager
import com.example.mandarinchat.utils.PinyinUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanjiFlashcardsScreen(
    onBack: () -> Unit,
    ttsManager: TtsManager
) {
    val context = LocalContext.current
    val viewModel: KanjiFlashcardsViewModel = viewModel()
    // Grupo efectivo: HSK seleccionados + "Mis palabras" si está activado
    val practiceCards by viewModel.practiceCards.collectAsStateWithLifecycle()
    val currentCardIndex by viewModel.currentCardIndex.collectAsStateWithLifecycle()
    val isFlipped by viewModel.isFlipped.collectAsStateWithLifecycle()
    val showAddDialog by viewModel.showAddDialog.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val successMessage by viewModel.successMessage.collectAsStateWithLifecycle()
    val isQuizMode by viewModel.isQuizMode.collectAsStateWithLifecycle()
    val quizOptions by viewModel.quizOptions.collectAsStateWithLifecycle()
    val selectedAnswerIndex by viewModel.selectedAnswerIndex.collectAsStateWithLifecycle()
    val isAnswerCorrect by viewModel.isAnswerCorrect.collectAsStateWithLifecycle()
    val correctAnswerIndex by viewModel.correctAnswerIndex.collectAsStateWithLifecycle()
    val showQuizCountDialog by viewModel.showQuizCountDialog.collectAsStateWithLifecycle()
    val quizCardCount by viewModel.quizCardCount.collectAsStateWithLifecycle()
    val isReviewingWithAI by viewModel.isReviewingWithAI.collectAsStateWithLifecycle()
    val reviewResults by viewModel.reviewResults.collectAsStateWithLifecycle()
    val showReviewDialog by viewModel.showReviewDialog.collectAsStateWithLifecycle()

    val selectedHskLevels by viewModel.selectedHskLevels.collectAsStateWithLifecycle()
    val includeUserWords by viewModel.includeUserWords.collectAsStateWithLifecycle()
    val hskWordCounts by viewModel.hskWordCounts.collectAsStateWithLifecycle()
    val showHskSelectionDialog by viewModel.showHskSelectionDialog.collectAsStateWithLifecycle()
    val isSessionActive by viewModel.isSessionActive.collectAsStateWithLifecycle()
    val sessionTimeRemaining by viewModel.sessionTimeRemaining.collectAsStateWithLifecycle()
    val sessionMode by viewModel.sessionMode.collectAsStateWithLifecycle()
    val showSessionResult by viewModel.showSessionResult.collectAsStateWithLifecycle()
    val sessionReviewedCount by viewModel.sessionReviewedCount.collectAsStateWithLifecycle()
    val sessionNewWordsCount by viewModel.sessionNewWordsCount.collectAsStateWithLifecycle()
    val sessionShowSentence by viewModel.sessionShowSentence.collectAsStateWithLifecycle()
    val sessionWordDurationMs by viewModel.sessionWordDurationMs.collectAsStateWithLifecycle()
    val reviewWordCount by viewModel.reviewWordCount.collectAsStateWithLifecycle()
    val newWordsCount by viewModel.newWordsCount.collectAsStateWithLifecycle()

    var showAddMenu by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf<KanjiCard?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadCards(context)
    }

    LaunchedEffect(currentCardIndex, isQuizMode) {
        if (isQuizMode && practiceCards.isNotEmpty()) {
            kotlinx.coroutines.delay(100)
        }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    LaunchedEffect(successMessage) {
        successMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // "Atrás" del sistema: primero sale de la sesión o del quiz, y después vuelve al chat
    BackHandler {
        when {
            isSessionActive -> viewModel.endSession()
            isQuizMode -> viewModel.toggleQuizMode()
            else -> onBack()
        }
    }

    if (isSessionActive) {
        SessionScreen(
            viewModel = viewModel,
            ttsManager = ttsManager
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Práctica de Hànzì") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showModeMenu = true }) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Modo de práctica"
                            )
                        }
                        DropdownMenu(
                            expanded = showModeMenu,
                            onDismissRequest = { showModeMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Tarjetas normales") },
                                onClick = {
                                    showModeMenu = false
                                    if (isQuizMode) viewModel.toggleQuizMode()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Adivinar Pinyin") },
                                onClick = {
                                    showModeMenu = false
                                    if (isQuizMode) {
                                        viewModel.toggleQuizMode()
                                    }
                                    viewModel.showQuizCountDialog()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                }
                            )
                        }
                    }

                    Box {
                        IconButton(onClick = { showAddMenu = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Añadir")
                        }
                        DropdownMenu(
                            expanded = showAddMenu,
                            onDismissRequest = { showAddMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Añadir") },
                                onClick = {
                                    showAddMenu = false
                                    viewModel.showAddDialog()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Revisar con IA") },
                                onClick = {
                                    showAddMenu = false
                                    viewModel.reviewCardsWithAI(context)
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                }
                            )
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
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HskSelectionCard(
                selectedLevels = selectedHskLevels,
                includeUserWords = includeUserWords,
                hskWordCounts = hskWordCounts,
                onSelectLevels = { viewModel.showHskSelectionDialog() },
                onStartReview = { viewModel.startSession(context, KanjiFlashcardsViewModel.SessionMode.REVIEW) },
                onStartNewWords = { viewModel.startSession(context, KanjiFlashcardsViewModel.SessionMode.NEW_WORDS) },
                showSentence = sessionShowSentence,
                wordDurationMs = sessionWordDurationMs,
                reviewWordCount = reviewWordCount,
                newWordsCount = newWordsCount,
                onShowSentenceChange = { viewModel.setSessionShowSentence(it) },
                onWordDurationChange = { viewModel.setSessionWordDurationMs(it) },
                onReviewWordCountChange = { viewModel.setReviewWordCount(it) },
                onNewWordsCountChange = { viewModel.setNewWordsCount(it) }
            )

            LearnedWordsSection(
                viewModel = viewModel,
                ttsManager = ttsManager,
                context = context
            )

            if (practiceCards.isNotEmpty()) {
                val currentCard = viewModel.getCurrentCard()
                if (currentCard != null && !isQuizMode) {
                    CardContent(
                        card = currentCard,
                        isFlipped = isFlipped,
                        onFlip = { viewModel.flipCard() },
                        onNext = { viewModel.nextCard() },
                        onPrevious = { viewModel.previousCard() },
                        onDelete = { showDeleteConfirmation = currentCard },
                        onPlayTts = { ttsManager.speak(currentCard.kanji) },
                        currentIndex = currentCardIndex,
                        totalCards = practiceCards.size
                    )
                } else if (currentCard != null && isQuizMode) {
                    QuizContent(
                        card = currentCard,
                        options = quizOptions,
                        selectedIndex = selectedAnswerIndex,
                        isCorrect = isAnswerCorrect,
                        correctIndex = correctAnswerIndex,
                        onSelectAnswer = { index ->
                            viewModel.selectQuizAnswer(index) { pinyin ->
                                ttsManager.speak(pinyin)
                            }
                        },
                        onNext = { viewModel.nextQuizCard() },
                        onPrevious = { viewModel.previousQuizCard() },
                        currentIndex = viewModel.getQuizCurrentIndex(),
                        totalCards = viewModel.getQuizTotalCards()
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddWordsDialog(
            onDismiss = { viewModel.hideAddDialog() },
            onAddManual = { kanji, pinyin, meaning, strokes ->
                viewModel.addCard(context, kanji, pinyin, meaning, strokes)
            },
            onGenerateAI = { query ->
                viewModel.generateWithAIAndAdd(context, query)
            },
            onImportJson = { jsonString ->
                viewModel.importFromJson(context, jsonString)
            },
            isGenerating = viewModel.isGeneratingWithAI.collectAsStateWithLifecycle().value
        )
    }

    if (showQuizCountDialog) {
        QuizCountDialog(
            currentCount = quizCardCount,
            maxCount = practiceCards.size,
            onDismiss = { viewModel.hideQuizCountDialog() },
            onConfirm = { count ->
                viewModel.startQuizMode(count)
            }
        )
    }

    if (showReviewDialog) {
        ReviewResultsDialog(
            results = reviewResults,
            isReviewing = isReviewingWithAI,
            onDismiss = { viewModel.hideReviewDialog() },
            onApplyCorrections = { results ->
                viewModel.applyCorrections(context, results)
            }
        )
    }

    if (showHskSelectionDialog) {
        HskSelectionDialog(
            selectedLevels = selectedHskLevels,
            includeUserWords = includeUserWords,
            hskWordCounts = hskWordCounts,
            onDismiss = { viewModel.hideHskSelectionDialog() },
            onToggleLevel = { level -> viewModel.toggleHskLevel(context, level) },
            onToggleUserWords = { viewModel.toggleIncludeUserWords(context) }
        )
    }

    if (showSessionResult) {
        SessionResultDialog(
            mode = sessionMode,
            reviewedCount = sessionReviewedCount,
            newWordsCount = sessionNewWordsCount,
            onDismiss = { viewModel.hideSessionResult() }
        )
    }

    showDeleteConfirmation?.let { cardToDelete ->
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = null },
            title = { Text("Eliminar hànzì") },
            text = {
                Column {
                    Text("¿Estás seguro de que quieres eliminar este hànzì?")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${cardToDelete.kanji} - ${cardToDelete.pinyin}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = cardToDelete.meaning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCard(context, cardToDelete)
                        showDeleteConfirmation = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HskSelectionCard(
    selectedLevels: Set<Int>,
    includeUserWords: Boolean,
    hskWordCounts: Map<Int, Int>,
    onSelectLevels: () -> Unit,
    onStartReview: () -> Unit,
    onStartNewWords: () -> Unit,
    showSentence: Boolean,
    wordDurationMs: Long,
    reviewWordCount: Int,
    newWordsCount: Int,
    onShowSentenceChange: (Boolean) -> Unit,
    onWordDurationChange: (Long) -> Unit,
    onReviewWordCountChange: (Int) -> Unit,
    onNewWordsCountChange: (Int) -> Unit
) {
    val totalWords = selectedLevels.sumOf { hskWordCounts[it] ?: 0 } +
            (if (includeUserWords) hskWordCounts.values.sum() else 0)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Niveles HSK",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                TextButton(onClick = onSelectLevels) {
                    Text("Seleccionar")
                }
            }

            if (selectedLevels.isNotEmpty() || includeUserWords) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    selectedLevels.sorted().forEach { level ->
                        AssistChip(
                            onClick = { },
                            label = { Text("HSK $level") },
                            leadingIcon = {
                                Text(
                                    text = "${hskWordCounts[level] ?: 0}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        )
                    }
                    if (includeUserWords) {
                        AssistChip(
                            onClick = { },
                            label = { Text("Mis palabras") },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "$totalWords palabras disponibles",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                Text(
                    text = "Selecciona niveles HSK o incluye tus palabras para practicar",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = showSentence,
                    onCheckedChange = onShowSentenceChange
                )
                Column {
                    Text(
                        text = "Mostrar frase generada",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Genera y escucha una frase con cada palabra",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tiempo por palabra",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onWordDurationChange((wordDurationMs - 2_000L).coerceAtLeast(6_000L)) },
                    enabled = wordDurationMs > 6_000L
                ) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (wordDurationMs > 6_000L) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.38f)
                    )
                }
                Text(
                    text = "${wordDurationMs / 1000}s",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                IconButton(
                    onClick = { onWordDurationChange((wordDurationMs + 2_000L).coerceAtMost(60_000L)) },
                    enabled = wordDurationMs < 60_000L
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Aumentar")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Palabras por repaso",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onReviewWordCountChange((reviewWordCount - 10).coerceAtLeast(10)) },
                    enabled = reviewWordCount > 10
                ) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (reviewWordCount > 10) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.38f)
                    )
                }
                Text(
                    text = "$reviewWordCount",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                IconButton(
                    onClick = { onReviewWordCountChange((reviewWordCount + 10).coerceAtMost(500)) },
                    enabled = reviewWordCount < 500
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Aumentar")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Palabras nuevas por sesión",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onNewWordsCountChange((newWordsCount - 5).coerceAtLeast(5)) },
                    enabled = newWordsCount > 5
                ) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (newWordsCount > 5) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.38f)
                    )
                }
                Text(
                    text = "$newWordsCount",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                IconButton(
                    onClick = { onNewWordsCountChange((newWordsCount + 5).coerceAtMost(50)) },
                    enabled = newWordsCount < 50
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Aumentar")
                }
            }

            Text(
                text = "Se repiten para completar $reviewWordCount palabras",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onStartReview,
                    modifier = Modifier.weight(1f),
                    enabled = selectedLevels.isNotEmpty() || includeUserWords
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Repaso")
                }
                OutlinedButton(
                    onClick = onStartNewWords,
                    modifier = Modifier.weight(1f),
                    enabled = selectedLevels.isNotEmpty() || includeUserWords
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Palabras nuevas")
                }
            }
        }
    }
}

@Composable
fun LearnedWordsSection(
    viewModel: KanjiFlashcardsViewModel,
    ttsManager: TtsManager,
    context: Context
) {
    val learnedWords by viewModel.learnedWords.collectAsStateWithLifecycle()
    val selectedWord by viewModel.selectedLearnedWord.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGeneratingSentence.collectAsStateWithLifecycle()
    val sentence by viewModel.generatedSentence.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshLearnedWords(context)
    }

    if (learnedWords.isEmpty()) return

    var showDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredWords = remember(searchQuery, learnedWords) {
        if (searchQuery.isBlank()) learnedWords
        else learnedWords.filter {
            it.kanji.contains(searchQuery) || it.pinyin.contains(searchQuery, ignoreCase = true) || it.meaning.contains(searchQuery, ignoreCase = true)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Palabras aprendidas",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${learnedWords.size} palabras vistas. Genera frases para practicar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = { showDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (selectedWord != null) "Cambiar palabra: ${selectedWord!!.kanji}" else "Seleccionar palabra aprendida")
            }

            if (selectedWord != null) {
                Divider()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = { },
                        label = {
                            Text(
                                text = "${selectedWord!!.kanji}  ${selectedWord!!.pinyin}",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    )
                    Text(
                        text = selectedWord!!.meaning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { viewModel.generateSentenceForWord(context, selectedWord!!) },
                    enabled = !isGenerating,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(if (isGenerating) "Generando..." else "Generar frase con esta palabra")
                }

                if (sentence != null) {
                    SentenceCard(
                        sentence = sentence!!,
                        viewModel = viewModel,
                        ttsManager = ttsManager
                    )
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Seleccionar palabra") },
            text = {
                Column {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Buscar...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                    ) {
                        items(filteredWords.size) { index ->
                            val word = filteredWords[index]
                            val isSelected = selectedWord?.kanji == word.kanji
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = "${word.kanji}  ${word.pinyin}",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                supportingContent = {
                                    Text(word.meaning, maxLines = 1)
                                },
                                leadingContent = {
                                    if (isSelected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                modifier = Modifier.clickable {
                                    viewModel.selectLearnedWord(word)
                                    showDialog = false
                                    searchQuery = ""
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false; searchQuery = "" }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
fun SentenceCard(
    sentence: GeneratedSentence,
    viewModel: KanjiFlashcardsViewModel,
    ttsManager: TtsManager
) {
    val showText by viewModel.showSentenceText.collectAsStateWithLifecycle()
    val explanation by viewModel.sentenceExplanation.collectAsStateWithLifecycle()
    val isLoadingExplanation by viewModel.isLoadingExplanation.collectAsStateWithLifecycle()
    val showExplanation by viewModel.showSentenceExplanation.collectAsStateWithLifecycle()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = { ttsManager.speak(sentence.chinese) },
                modifier = Modifier
                    .size(56.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Escuchar frase",
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { viewModel.toggleShowSentenceText() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (showText) "Ocultar Texto" else "Mostrar Texto")
                }
                OutlinedButton(
                    onClick = { viewModel.requestSentenceExplanation() },
                    enabled = !isLoadingExplanation,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isLoadingExplanation) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(if (showExplanation && explanation != null) "Ocultar" else "Explicar")
                    }
                }
            }

            if (showText) {
                val words = remember(sentence.chinese) {
                    PinyinUtils.getWordsWithPinyin(sentence.chinese)
                }
                var speakingWord by remember { mutableStateOf("") }

                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val density = LocalDensity.current
                    val maxAvailableWidth = with(density) {
                        constraints.maxWidth.toDp() - 32.dp
                    }

                    val estimatedCharWidth = 22.dp
                    val paddingBetweenWords = 8.dp

                    val wordRows = remember(words, maxAvailableWidth) {
                        if (words.isEmpty() || maxAvailableWidth <= 0.dp) {
                            listOf(words)
                        } else {
                            val targetWidthValue = maxAvailableWidth.value * 0.9f
                            val paddingValue = paddingBetweenWords.value
                            val charWidthValue = estimatedCharWidth.value
                            val estimatedMaxCharsPerLine = ((targetWidthValue - paddingValue) / (charWidthValue + paddingValue)).toInt()
                            val maxCharsPerLine = maxOf(2, estimatedMaxCharsPerLine)

                            val rows = mutableListOf<List<Pair<String, String>>>()
                            var currentRow = mutableListOf<Pair<String, String>>()
                            var currentCharCount = 0

                            words.forEach { wordPair ->
                                val (word, _) = wordPair
                                if (currentCharCount + word.length > maxCharsPerLine) {
                                    if (currentRow.isNotEmpty()) {
                                        rows.add(currentRow)
                                        currentRow = mutableListOf()
                                        currentCharCount = 0
                                    }
                                    if (word.length > maxCharsPerLine) {
                                        rows.add(listOf(wordPair))
                                    } else {
                                        currentRow.add(wordPair)
                                        currentCharCount = word.length
                                    }
                                } else {
                                    currentRow.add(wordPair)
                                    currentCharCount += word.length
                                }
                            }
                            if (currentRow.isNotEmpty()) {
                                rows.add(currentRow)
                            }
                            if (rows.isEmpty()) listOf(words) else rows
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
                                rowWords.forEach { (word, pinyin) ->
                                    val isWordSpeaking = speakingWord == word
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .clickable {
                                                if (isWordSpeaking) {
                                                    ttsManager.stop()
                                                    speakingWord = ""
                                                } else {
                                                    ttsManager.stop()
                                                    speakingWord = word
                                                    ttsManager.speak(word) {
                                                        speakingWord = ""
                                                    }
                                                }
                                            }
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            word.forEach { char ->
                                                Text(
                                                    text = char.toString(),
                                                    fontSize = 22.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isWordSpeaking) Color(0xFFFFEB3B)
                                                    else MaterialTheme.colorScheme.onSurface,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Text(
                                            text = pinyin,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isWordSpeaking) Color(0xFFFFEB3B)
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = sentence.pinyin,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }

            if (showExplanation && explanation != null) {
                Divider()
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val expl = explanation
                        if (expl != null) {
                            val annotatedText = parseMarkdownText(expl)
                            Text(
                                text = annotatedText,
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }
            }

            if (showText) {
                Divider()
                Text(
                    text = sentence.meaning,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun parseMarkdownText(text: String): androidx.compose.ui.text.AnnotatedString {
    val builder = androidx.compose.ui.text.AnnotatedString.Builder()
    var i = 0
    while (i < text.length) {
        if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
            val end = text.indexOf("**", i + 2)
            if (end != -1) {
                val boldText = text.substring(i + 2, end)
                builder.pushStyle(
                    style = androidx.compose.ui.text.SpanStyle(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.2.sp
                    )
                )
                builder.append(boldText)
                builder.pop()
                i = end + 2
            } else {
                builder.append(text[i])
                i++
            }
        } else {
            builder.append(text[i])
            i++
        }
    }
    return builder.toAnnotatedString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    viewModel: KanjiFlashcardsViewModel,
    ttsManager: TtsManager
) {
    val sessionTimeRemaining by viewModel.sessionTimeRemaining.collectAsStateWithLifecycle()
    val sessionDurationMs by viewModel.sessionDurationMs.collectAsStateWithLifecycle()
    val sessionMode by viewModel.sessionMode.collectAsStateWithLifecycle()
    val sessionReviewedCount by viewModel.sessionReviewedCount.collectAsStateWithLifecycle()
    val sessionNewWordsCount by viewModel.sessionNewWordsCount.collectAsStateWithLifecycle()
    val sessionWordIndex by viewModel.sessionWordIndex.collectAsStateWithLifecycle()
    val sessionWords by viewModel.sessionWords.collectAsStateWithLifecycle()

    val currentWord = remember(sessionWordIndex, sessionWords) {
        if (sessionWordIndex in sessionWords.indices) sessionWords[sessionWordIndex] else null
    }

    val pendingTtsText by viewModel.pendingTtsText.collectAsStateWithLifecycle()
    LaunchedEffect(pendingTtsText) {
        if (pendingTtsText != null) {
            ttsManager.speak(pendingTtsText!!) {
                viewModel.markSessionWordSpeechDone()
            }
            viewModel.consumePendingTts()
        }
    }

    val sessionSentence by viewModel.sessionSentence.collectAsStateWithLifecycle()
    val isLoadingSessionSentence by viewModel.isLoadingSessionSentence.collectAsStateWithLifecycle()
    val sessionSentenceExplanation by viewModel.sessionSentenceExplanation.collectAsStateWithLifecycle()

    LaunchedEffect(sessionSentence) {
        val payload = sessionSentence
        if (payload != null) {
            ttsManager.speak(payload.sentence.chinese) {
                viewModel.markSessionSentenceSpeechDone(payload.seq)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (sessionMode == KanjiFlashcardsViewModel.SessionMode.REVIEW) {
                            "Repaso - ${viewModel.formatTimeRemaining()}"
                        } else {
                            "Palabras nuevas - ${viewModel.formatTimeRemaining()}"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.endSession() }) {
                        Icon(Icons.Default.Close, contentDescription = "Terminar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (sessionMode == KanjiFlashcardsViewModel.SessionMode.REVIEW) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LinearProgressIndicator(
                progress = if (sessionDurationMs > 0L) sessionTimeRemaining.toFloat() / sessionDurationMs else 0f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (sessionTimeRemaining > 60_000L) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )

            Text(
                text = "$sessionReviewedCount palabras revisadas",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (currentWord != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                val density = LocalDensity.current
                                val maxWidthDp = with(density) { constraints.maxWidth.toDp() }
                                val charCount = maxOf(1, currentWord.kanji.length)
                                val maxFontSizeDp = maxWidthDp.value / charCount - 8f
                                val fontSizeDp = if (maxFontSizeDp < 112f) maxFontSizeDp else 112f
                                val fontSize = with(density) { fontSizeDp.dp.toSp() }

                                Text(
                                    text = currentWord.kanji,
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = fontSize,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = currentWord.pinyin,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = currentWord.meaning,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            if (currentWord.hskLevel != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "HSK ${currentWord.hskLevel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (sessionSentence != null) {
                    val sessionExplanation = sessionSentenceExplanation
                    val sentencePayload = sessionSentence
                    if (sessionExplanation != null && sentencePayload != null) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!ttsManager.isCurrentlySpeaking()) {
                                        ttsManager.speak(sentencePayload.sentence.chinese) {
                                            viewModel.markSessionSentenceSpeechDone(sentencePayload.seq)
                                        }
                                    }
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = parseMarkdownText(sessionExplanation),
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = 24.sp
                                )
                            }
                        }
                    }
                } else if (isLoadingSessionSentence) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Generando frase...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (currentWord != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            currentWord?.let { viewModel.markWordNeedsReview(it) }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("No recuerdo")
                    }

                    Button(
                        onClick = {
                            currentWord?.let { viewModel.markWordKnown(it) }
                            ttsManager.speak(currentWord?.kanji ?: "")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lo sé")
                    }
                }
            }
        }
    }
}

@Composable
fun SessionResultDialog(
    mode: KanjiFlashcardsViewModel.SessionMode,
    reviewedCount: Int,
    newWordsCount: Int,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sesión completada") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (mode == KanjiFlashcardsViewModel.SessionMode.REVIEW) {
                                "Repaso completado"
                            } else {
                                "Aprendizaje completado"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "$reviewedCount palabras revisadas",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        if (mode == KanjiFlashcardsViewModel.SessionMode.NEW_WORDS && newWordsCount > 0) {
                            Text(
                                text = "$newWordsCount palabras nuevas aprendidas",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
fun HskSelectionDialog(
    selectedLevels: Set<Int>,
    includeUserWords: Boolean,
    hskWordCounts: Map<Int, Int>,
    onDismiss: () -> Unit,
    onToggleLevel: (Int) -> Unit,
    onToggleUserWords: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Seleccionar niveles HSK") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Selecciona los niveles que quieres practicar:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                for (level in 1..6) {
                    val isSelected = level in selectedLevels
                    val wordCount = hskWordCounts[level] ?: 0

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleLevel(level) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "HSK $level",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$wordCount palabras",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onToggleLevel(level) }
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleUserWords() },
                    colors = CardDefaults.cardColors(
                        containerColor = if (includeUserWords) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Mis palabras",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Palabras añadidas manualmente",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Checkbox(
                            checked = includeUserWords,
                            onCheckedChange = { onToggleUserWords() }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Aceptar")
            }
        }
    )
}

@Composable
fun AddWordsDialog(
    onDismiss: () -> Unit,
    onAddManual: (String, String, String, Int?) -> Unit,
    onGenerateAI: (String) -> Unit,
    onImportJson: (String) -> Unit,
    isGenerating: Boolean
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Manual", "IA", "JSON")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir hànzì") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> ManualAddTab(onAdd = onAddManual)
                    1 -> AiGenerateTab(onGenerate = onGenerateAI, isGenerating = isGenerating)
                    2 -> JsonImportTab(onImport = onImportJson)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isGenerating) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun ManualAddTab(onAdd: (String, String, String, Int?) -> Unit) {
    var kanji by remember { mutableStateOf("") }
    var pinyin by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var strokes by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = kanji,
            onValueChange = { kanji = it },
            label = { Text("Hànzì *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pinyin,
            onValueChange = { pinyin = it },
            label = { Text("Pinyin *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = meaning,
            onValueChange = { meaning = it },
            label = { Text("Significado *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = strokes,
            onValueChange = { strokes = it },
            label = { Text("Trazos (opcional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onAdd(kanji, pinyin, meaning, strokes.toIntOrNull())
                kanji = ""
                pinyin = ""
                meaning = ""
                strokes = ""
            },
            enabled = kanji.isNotBlank() && pinyin.isNotBlank() && meaning.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Añadir")
        }
    }
}

@Composable
private fun AiGenerateTab(onGenerate: (String) -> Unit, isGenerating: Boolean) {
    var query by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Escribe caracteres o palabras en español. La IA generará la información.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Caracteres o palabras") },
            placeholder = { Text("Ej: 人 水, persona agua") },
            singleLine = false,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isGenerating
        )
        if (isGenerating) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generando...", style = MaterialTheme.typography.bodySmall)
            }
        }
        Button(
            onClick = {
                if (query.isNotBlank()) {
                    onGenerate(query.trim())
                    query = ""
                }
            },
            enabled = query.isNotBlank() && !isGenerating,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Generar con IA")
        }
    }
}

@Composable
private fun JsonImportTab(onImport: (String) -> Unit) {
    var jsonText by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Formato: [{\"kanji\":\"字\",\"pinyin\":\"zì\",\"meaning\":\"letra\"}]",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = jsonText,
            onValueChange = { jsonText = it },
            label = { Text("JSON") },
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
            maxLines = 8
        )
        Button(
            onClick = {
                onImport(jsonText)
                jsonText = ""
            },
            enabled = jsonText.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Importar")
        }
    }
}

@Composable
fun CardContent(
    card: KanjiCard,
    isFlipped: Boolean,
    onFlip: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onDelete: () -> Unit,
    onPlayTts: () -> Unit,
    currentIndex: Int,
    totalCards: Int
) {
    val rotation = animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 600),
        label = "card_rotation"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "${currentIndex + 1} / $totalCards",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onFlip)
        ) {
            if (rotation.value < 90f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(rotation.value),
                    contentAlignment = Alignment.Center
                ) {
                    CardFront(card = card, onPlayTts = onPlayTts)
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(rotation.value - 180f),
                    contentAlignment = Alignment.Center
                ) {
                    CardBack(card = card)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Anterior")
            }

            IconButton(
                onClick = onFlip,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Voltear")
            }

            IconButton(onClick = onNext) {
                Icon(Icons.Default.ArrowForward, contentDescription = "Siguiente")
            }

            IconButton(
                onClick = onDelete,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
fun CardFront(card: KanjiCard, onPlayTts: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = card.kanji,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 120.sp,
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        IconButton(
            onClick = onPlayTts,
            modifier = Modifier.size(56.dp)
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Reproducir",
                modifier = Modifier.size(32.dp)
            )
        }
        Text(
            text = "Toca para ver la información",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CardBack(card: KanjiCard) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = card.kanji,
            style = MaterialTheme.typography.displayMedium.copy(
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Pinyin",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = card.pinyin,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Significado",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = card.meaning,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (card.strokes != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Trazos: ${card.strokes}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (card.hskLevel != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "HSK ${card.hskLevel}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Toca para volver",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun QuizCountDialog(
    currentCount: Int,
    maxCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var countText by remember { mutableStateOf(currentCount.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cantidad de hànzì a practicar") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Selecciona cuántos hànzì quieres practicar (máximo: $maxCount)",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = countText,
                    onValueChange = { newValue ->
                        if (newValue.isEmpty() || newValue.all { it.isDigit() }) {
                            countText = newValue
                        }
                    },
                    label = { Text("Cantidad") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val count = countText.toIntOrNull() ?: 20
                    val validCount = count.coerceIn(1, maxCount)
                    onConfirm(validCount)
                },
                enabled = countText.isNotBlank() && countText.toIntOrNull()?.let { it in 1..maxCount } == true
            ) {
                Text("Comenzar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun QuizContent(
    card: KanjiCard,
    options: List<String>,
    selectedIndex: Int?,
    isCorrect: Boolean?,
    correctIndex: Int,
    onSelectAnswer: (Int) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    currentIndex: Int,
    totalCards: Int
) {
    var showMeaning by remember { mutableStateOf(false) }

    LaunchedEffect(currentIndex) {
        showMeaning = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "${currentIndex + 1} / $totalCards",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = selectedIndex != null) {
                    if (selectedIndex != null) {
                        showMeaning = !showMeaning
                    }
                },
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = card.kanji,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 70.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (selectedIndex == null) {
                    Text(
                        text = "¿Cuál es el pinyin correcto?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (showMeaning) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Significado:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = card.meaning,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Toca el hànzì para ver el significado",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEachIndexed { index, pinyin ->
                val isSelected = selectedIndex == index
                val isCorrectAnswer = index == correctIndex
                val showResult = selectedIndex != null

                val containerColor = when {
                    showResult && isCorrectAnswer -> MaterialTheme.colorScheme.primaryContainer
                    showResult && isSelected && !isCorrectAnswer -> MaterialTheme.colorScheme.errorContainer
                    isSelected -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }

                val contentColor = when {
                    showResult && isCorrectAnswer -> MaterialTheme.colorScheme.onPrimaryContainer
                    showResult && isSelected && !isCorrectAnswer -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = selectedIndex == null) {
                            onSelectAnswer(index)
                        },
                    colors = CardDefaults.cardColors(containerColor = containerColor)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pinyin,
                            style = MaterialTheme.typography.titleLarge,
                            color = contentColor
                        )
                        if (showResult) {
                            if (isCorrectAnswer) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Correcto",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            } else if (isSelected) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Incorrecto",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedIndex != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isCorrect == true) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isCorrect == true) {
                            "¡Correcto! El pinyin es: ${card.pinyin}"
                        } else {
                            "Incorrecto. El pinyin correcto es: ${card.pinyin}"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isCorrect == true) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Anterior")
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Default.ArrowForward, contentDescription = "Siguiente")
            }
        }
    }
}

@Composable
fun ReviewResultsDialog(
    results: List<CardReviewResult>,
    isReviewing: Boolean,
    onDismiss: () -> Unit,
    onApplyCorrections: (List<CardReviewResult>) -> Unit
) {
    val errorResults = results.filter { it.hasErrors }
    val correctResults = results.filter { !it.hasErrors }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isReviewing) "Revisando hànzì..."
                else "Resultados de la revisión"
            )
        },
        text = {
            if (isReviewing) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "La IA está revisando tus hànzì...",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (errorResults.isEmpty()) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (errorResults.isEmpty()) {
                                    "✓ Todos los hànzì están correctos"
                                } else {
                                    "⚠ Se encontraron ${errorResults.size} hànzì con errores"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (errorResults.isEmpty()) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                            Text(
                                text = "${correctResults.size} correctos, ${errorResults.size} con errores",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (errorResults.isEmpty()) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        }
                    }

                    if (errorResults.isNotEmpty()) {
                        Text(
                            text = "Hànzì con errores:",
                            style = MaterialTheme.typography.titleSmall
                        )

                        errorResults.forEach { result ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = result.card.kanji,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = result.card.pinyin,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                    Text(
                                        text = result.card.meaning,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    result.errors.forEach { error ->
                                        Text(
                                            text = "• $error",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    if (result.correctedKanji != null || result.correctedPinyin != null || result.correctedMeaning != null) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                        Text(
                                            text = "Correcciones sugeridas:",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (result.correctedKanji != null && result.correctedKanji != result.card.kanji) {
                                            Text(
                                                text = "Hànzì: ${result.correctedKanji}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (result.correctedPinyin != null && result.correctedPinyin != result.card.pinyin) {
                                            Text(
                                                text = "Pinyin: ${result.correctedPinyin}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (result.correctedMeaning != null && result.correctedMeaning != result.card.meaning) {
                                            Text(
                                                text = "Significado: ${result.correctedMeaning}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isReviewing && errorResults.isNotEmpty()) {
                TextButton(onClick = { onApplyCorrections(errorResults) }) {
                    Text("Aplicar correcciones")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isReviewing) "Cancelar" else "Cerrar")
            }
        }
    )
}
