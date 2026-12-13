package com.example.mandarinchat.ui.youtube

import androidx.activity.compose.BackHandler

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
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
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.mandarinchat.data.YoutubePracticeDeck
import com.example.mandarinchat.tts.TtsManager
import com.example.mandarinchat.youtube.YoutubePdfExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
    val inspected by viewModel.inspectedDeck.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()

    // "Atrás" del sistema: primero sale del repaso o del detalle, y después vuelve al chat
    BackHandler {
        when {
            activeDeck != null -> viewModel.exitSession(context)
            inspected != null -> viewModel.closeInspection()
            else -> onBack()
        }
    }

    var url by remember { mutableStateOf("") }
    var deckToDelete by remember { mutableStateOf<YoutubePracticeDeck?>(null) }

    LaunchedEffect(Unit) {
        // El audio lo gestiona la VM en cada transición de fase
        viewModel.attachTts(ttsManager)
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
            onResume = { viewModel.resume() },
            onPrevious = { viewModel.moveWord(-1) },
            onNext = { viewModel.moveWord(1) }
        )
        return
    }

    val viewing = inspected
    if (viewing != null) {
        YoutubeDeckDetailView(
            deck = viewing,
            onClose = { viewModel.closeInspection() },
            onToggle = { index, excluded -> viewModel.setItemExcluded(index, excluded) },
            onSelectAll = { viewModel.setAllExcluded(false) },
            onDeselectAll = { viewModel.setAllExcluded(true) },
            onToggleGroup = { level, selectGroup -> viewModel.setGroupExcluded(level, !selectGroup) },
            onExport = {
                scope.launch {
                    try {
                        val file = withContext(Dispatchers.IO) { YoutubePdfExporter.export(context, viewing) }
                        sharePdf(context, file)
                    } catch (e: Exception) {
                        Toast.makeText(context, "No se pudo crear el PDF: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onStart = { viewModel.startInspected() }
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
                    onOpen = { viewModel.inspectDeck(savedDeck) },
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

/** Abre el selector de compartir del sistema con el PDF generado. */
private fun sharePdf(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Exportar repaso"))
}

@Composable
private fun SavedDeckCard(
    deck: YoutubePracticeDeck,
    onOpen: () -> Unit,
    onContinue: () -> Unit,
    onDelete: () -> Unit
) {
    val selected = deck.items.count { !it.excluded }
    val done = doneCount(deck)
    val finished = deck.currentIndex >= deck.items.size
    val trackInfo = deck.trackLabel + if (deck.hasPinyin) " (con pinyin)" else ""

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
    ) {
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
                text = "$done/$selected palabras seleccionadas · $trackInfo",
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
                    enabled = selected > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            finished -> "Repetir"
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

/** Palabras marcadas ya repasadas (solo cuenta las que están antes del índice actual). */
private fun doneCount(deck: YoutubePracticeDeck): Int =
    deck.items.take(deck.currentIndex.coerceIn(0, deck.items.size)).count { !it.excluded }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YoutubeDeckDetailView(
    deck: YoutubePracticeDeck,
    onClose: () -> Unit,
    onToggle: (index: Int, excluded: Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onToggleGroup: (hskLevel: Int?, selectGroup: Boolean) -> Unit,
    onExport: () -> Unit,
    onStart: () -> Unit
) {
    val selected = deck.items.count { !it.excluded }
    val finished = deck.currentIndex >= deck.items.size
    val inProgress = doneCount(deck) > 0 && !finished

    // Grupos por dificultad: HSK 1..6 y, al final, las palabras fuera de HSK
    val groups = deck.items.map { it.hskLevel }.distinct()
        .sortedWith(compareBy<Int?> { it == null }.thenBy { it ?: 0 })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(deck.title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        bottomBar = {
            // Se separa de la barra de navegación del sistema (botones o gestos)
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Button(
                    onClick = onStart,
                    enabled = selected > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        when {
                            finished -> "Repetir ($selected palabras)"
                            inProgress -> "Continuar ($selected palabras)"
                            else -> "Empezar ($selected palabras)"
                        }
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "$selected de ${deck.items.size} palabras seleccionadas",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                OutlinedButton(onClick = onSelectAll) { Text("Seleccionar todas") }
                OutlinedButton(onClick = onDeselectAll) { Text("Deseleccionar todas") }
            }

            // Selección por grupos de dificultad
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp)
            ) {
                groups.forEach { level ->
                    val inGroup = deck.items.filter { it.hskLevel == level }
                    val selectedInGroup = inGroup.count { !it.excluded }
                    val allSelected = selectedInGroup == inGroup.size
                    val label = level?.let { "HSK $it" } ?: "Fuera de HSK"
                    FilterChip(
                        selected = allSelected,
                        onClick = { onToggleGroup(level, !allSelected) },
                        label = { Text("$label  $selectedInGroup/${inGroup.size}") }
                    )
                }
            }

            OutlinedButton(
                onClick = onExport,
                enabled = selected > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Exportar PDF ($selected palabras)")
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(deck.items) { index, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(index, !item.excluded) }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = !item.excluded,
                            onCheckedChange = { onToggle(index, !it) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.chinese,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.excluded) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.pinyin,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = item.meaning.ifBlank { "(sin traducción)" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = item.hskLevel?.let { "HSK $it" } ?: "Fuera de HSK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
    onResume: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    // Solo cuentan las palabras marcadas
    val total = deck.items.count { !it.excluded }
    val done = doneCount(deck)
    val item = if (phase != YoutubePhase.FINISHED) deck.items.getOrNull(deck.currentIndex) else null
    val showChinese = phase == YoutubePhase.CHINESE
    val paused = phase == YoutubePhase.PAUSED
    val finished = phase == YoutubePhase.FINISHED
    val hasPrevious = deck.items.take(deck.currentIndex.coerceIn(0, deck.items.size)).any { !it.excluded }


    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Práctica YouTube · ${minOf(done + 1, total)}/$total")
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
                progress = { if (total > 0) done.toFloat() / total else 0f },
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

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onPrevious,
                    enabled = hasPrevious,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Anterior")
                }
                if (finished) {
                    Button(onClick = onClose, modifier = Modifier.weight(1f)) {
                        Text("Volver")
                    }
                } else {
                    OutlinedButton(
                        onClick = { if (paused) onResume() else onPause() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (paused) "Reanudar" else "Pausar")
                    }
                }
                OutlinedButton(
                    onClick = onNext,
                    enabled = !finished,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Siguiente")
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}
