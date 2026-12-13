package com.example.mandarinchat.ui.youtube

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mandarinchat.data.YoutubePracticeDeck
import com.example.mandarinchat.tts.TtsManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YoutubePracticeScreen(
    onBack: () -> Unit,
    ttsManager: TtsManager
) {
    val context = LocalContext.current
    val viewModel: YoutubePracticeViewModel = viewModel()
    val decks by viewModel.decks.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val analysisStatus by viewModel.analysisStatus.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val activeDeck by viewModel.activeDeck.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()

    var url by remember { mutableStateOf("") }
    var deckToDelete by remember { mutableStateOf<YoutubePracticeDeck?>(null) }

    LaunchedEffect(Unit) {
        viewModel.load(context)
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    val deck = activeDeck
    if (deck != null) {
        YoutubeSessionView(
            deck = deck,
            phase = phase,
            ttsManager = ttsManager,
            onClose = { viewModel.exitSession(context) },
            onPause = { viewModel.pause() },
            onResume = { viewModel.resume() }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Práctica YouTube") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Enlace de YouTube") },
                placeholder = { Text("https://www.youtube.com/watch?v=...") },
                singleLine = true,
                enabled = !isAnalyzing,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { viewModel.analyze(context, url) },
                enabled = url.isNotBlank() && !isAnalyzing,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isAnalyzing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analizando...")
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analizar subtítulos en chino")
                }
            }

            if (analysisStatus.isNotBlank()) {
                Text(
                    text = analysisStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = "Repasos guardados",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (decks.isEmpty()) {
                Text(
                    text = "Aún no tienes repasos. Pega un enlace de un video con subtítulos en chino.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            decks.forEach { savedDeck ->
                SavedDeckCard(
                    deck = savedDeck,
                    onContinue = { viewModel.openDeck(savedDeck) },
                    onDelete = { deckToDelete = savedDeck }
                )
            }
        }
    }

    deckToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { deckToDelete = null },
            title = { Text("Eliminar repaso") },
            text = { Text("¿Eliminar \"${target.title}\"? Se perderá el progreso.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDeck(context, target.videoId)
                        deckToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deckToDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun SavedDeckCard(
    deck: YoutubePracticeDeck,
    onContinue: () -> Unit,
    onDelete: () -> Unit
) {
    val total = deck.items.size
    val done = deck.currentIndex.coerceIn(0, total)
    val finished = total > 0 && done >= total
    val trackInfo = deck.trackLabel + if (deck.hasPinyin) " (con pinyin)" else ""

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = deck.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2
            )
            Text(
                text = "$done/$total palabras · $trackInfo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onContinue,
                    enabled = !finished && total > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            finished -> "Completado"
                            done > 0 -> "Continuar"
                            else -> "Empezar"
                        }
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar repaso")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YoutubeSessionView(
    deck: YoutubePracticeDeck,
    phase: YoutubePhase,
    ttsManager: TtsManager,
    onClose: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit
) {
    val total = deck.items.size
    val item = if (phase != YoutubePhase.FINISHED) deck.items.getOrNull(deck.currentIndex) else null
    val showChinese = phase == YoutubePhase.CHINESE
    val paused = phase == YoutubePhase.PAUSED
    val finished = phase == YoutubePhase.FINISHED

    // Fase en chino: leer la palabra en voz alta
    LaunchedEffect(item?.chinese, phase) {
        if (phase == YoutubePhase.CHINESE && item != null) {
            ttsManager.speak(item.chinese)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Práctica YouTube · ${minOf(deck.currentIndex + 1, total)}/$total")
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Salir")
                    }
                }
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
                progress = { if (total > 0) deck.currentIndex.toFloat() / total else 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    when {
                        finished -> {
                            Text(
                                text = "Repaso completado",
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "$total palabras repasadas",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        item != null && showChinese -> {
                            Text(
                                text = item.chinese,
                                fontSize = 64.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = item.pinyin,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.meaning.ifBlank { "(sin traducción)" },
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = item.sourceLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        item != null -> {
                            // Fase en español: solo el significado
                            Text(
                                text = item.meaning.ifBlank { "(sin traducción)" },
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            if (paused) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Pausado",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (finished) {
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text("Volver a repasos")
                }
            } else {
                OutlinedButton(
                    onClick = { if (paused) onResume() else onPause() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (paused) "Reanudar" else "Pausar")
                }
            }
        }
    }
}
