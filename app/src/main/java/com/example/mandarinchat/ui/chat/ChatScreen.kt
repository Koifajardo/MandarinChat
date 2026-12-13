package com.example.mandarinchat.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mandarinchat.data.Message
import com.example.mandarinchat.tts.TtsManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import com.example.mandarinchat.ui.settings.SettingsScreen
import com.example.mandarinchat.preferences.FontSizePreferences
import com.example.mandarinchat.preferences.AiRolePreferences
import com.example.mandarinchat.preferences.LineWidthPreferences
import com.example.mandarinchat.utils.PinyinUtils
import com.example.mandarinchat.utils.TextUtils
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel = viewModel()
) {
    val context = LocalContext.current
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var messageText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    
    // Inicializar TTS
    val ttsManager = remember {
        TtsManager(context)
    }
    
    var isTtsInitialized by remember { mutableStateOf(false) }
    var currentlySpeakingMessageId by remember { mutableStateOf<String?>(null) }
    var showTtsHelp by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showKanjiFlashcards by remember { mutableStateOf(false) }
    var showSentencePractice by remember { mutableStateOf(false) }
    var showYoutubePractice by remember { mutableStateOf(false) }
    var showEpubReader by remember { mutableStateOf(false) }
    
    // Inicializar y actualizar rol de IA cuando cambie
    LaunchedEffect(showSettings) {
        // Actualizar rol cuando se cierra la pantalla de configuración
        if (!showSettings) {
            val aiRole = AiRolePreferences.getAiRole(context)
            viewModel.setAiRole(aiRole)
            android.util.Log.d("ChatScreen", "Rol de IA actualizado: ${aiRole.displayName}")
        }
    }
    
    // Inicializar rol al inicio
    LaunchedEffect(Unit) {
            val aiRole = AiRolePreferences.getAiRole(context)
            viewModel.setAiRole(aiRole)
            android.util.Log.d("ChatScreen", "Rol de IA configurado inicialmente: ${aiRole.displayName}")
    }
    
    LaunchedEffect(Unit) {
        android.util.Log.d("ChatScreen", "Iniciando inicialización de TTS...")
        ttsManager.initialize { success ->
            android.util.Log.d("ChatScreen", "Callback de inicialización recibido: $success")
            isTtsInitialized = success
            android.util.Log.d("ChatScreen", "TTS inicializado: $success, isTtsInitialized actualizado a: $isTtsInitialized")
            if (!success) {
                android.util.Log.e("ChatScreen", "TTS no se pudo inicializar. Verifica que Google TTS y el paquete de idioma chino estén instalados.")
                // Mostrar ayuda automáticamente si el TTS no se inicializa
                showTtsHelp = true
            } else {
                android.util.Log.d("ChatScreen", "TTS inicializado correctamente, iconos deberían aparecer")
            }
        }
    }
    
    DisposableEffect(Unit) {
        onDispose {
            ttsManager.release()
        }
    }

    // Scroll automático al final cuando hay nuevos mensajes
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    // Mostrar pantalla de práctica de frases si está activa
    if (showSentencePractice) {
        com.example.mandarinchat.ui.sentence.SentencePracticeScreen(
            onBack = { showSentencePractice = false }
        )
        return
    }
    
    // Mostrar pantalla de práctica con subtítulos de YouTube si está activa
    if (showYoutubePractice) {
        com.example.mandarinchat.ui.youtube.YoutubePracticeScreen(
            onBack = { showYoutubePractice = false },
            ttsManager = ttsManager
        )
        return
    }

    // Mostrar pantalla de tarjetas de kanjis si está activa
    if (showKanjiFlashcards) {
        com.example.mandarinchat.ui.kanji.KanjiFlashcardsScreen(
            onBack = { showKanjiFlashcards = false },
            ttsManager = ttsManager
        )
        return
    }
    
    // Mostrar pantalla de lector EPUB si está activa
    if (showEpubReader) {
        com.example.mandarinchat.ui.epub.EpubReaderScreen(
            onBack = { showEpubReader = false }
        )
        return
    }
    
    // Mostrar pantalla de configuración si está activa
    if (showSettings) {
        SettingsScreen(
            onBack = { showSettings = false }
        )
        return
    }
    
    // Mostrar pantalla de detalle si hay un mensaje seleccionado
    val selectedMessage by viewModel.selectedMessage.collectAsStateWithLifecycle()
    if (selectedMessage != null) {
        DetailScreen(
            viewModel = viewModel,
            onDismiss = { viewModel.closeDetailScreen() }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Barra superior con botones de configuración y modo de respuestas automáticas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Botón para práctica de Hànzì (a la izquierda)
            IconButton(
                onClick = { showKanjiFlashcards = true },
                modifier = Modifier.padding(end = 8.dp)
            ) {
                // Icono personalizado con carácter chino 字 (zì - carácter)
                Text(
                    text = "字",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            
            // Botón para práctica de frases (a la izquierda)
            IconButton(
                onClick = { showSentencePractice = true },
                modifier = Modifier.padding(end = 8.dp)
            ) {
                // Icono personalizado con carácter chino 句 (jù - frase)
                Text(
                    text = "句",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            
            // Botón para práctica con subtítulos de YouTube (a la izquierda)
            IconButton(
                onClick = { showYoutubePractice = true },
                modifier = Modifier.padding(end = 8.dp)
            ) {
                // Icono con carácter chino 视 (shì - ver, video)
                Text(
                    text = "视",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Botón para lector EPUB (a la izquierda)
            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = {
                    PlainTooltip {
                        Text("Lector EPUB")
                    }
                },
                state = rememberTooltipState()
            ) {
                IconButton(
                    onClick = { showEpubReader = true },
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    // Icono personalizado con carácter chino 书 (shū - libro)
                    Text(
                        text = "书",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            
            // Espaciador para empujar los botones a la derecha
            Spacer(modifier = Modifier.weight(1f))
            
            // Toggle de respuestas automáticas de la IA
            val autoResponseEnabled by viewModel.autoResponseEnabled.collectAsStateWithLifecycle()
            IconButton(
                onClick = { 
                    viewModel.toggleAutoResponse()
                    // Mostrar toast indicando el nuevo estado
                    val nuevoEstado = !autoResponseEnabled
                    val mensaje = if (nuevoEstado) {
                        "Respuestas automáticas de la IA activadas"
                    } else {
                        "Respuestas automáticas de la IA desactivadas"
                    }
                    Toast.makeText(context, mensaje, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.padding(end = 8.dp)
            ) {
                if (autoResponseEnabled) {
                    // Dos personas (usuario + IA)
                    Box(modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Desactivar respuestas automáticas de la IA",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(18.dp)
                                .offset(x = (-4).dp, y = 0.dp)
                        )
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(18.dp)
                                .offset(x = 4.dp, y = 0.dp)
                        )
                    }
                } else {
                    // Una persona (solo usuario)
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Activar respuestas automáticas de la IA",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Configuración"
                )
            }
        }
        
        // Lista de mensajes
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "你好！用中文写一条消息开始聊天。",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(32.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(messages) { messageIndex, message ->
                    if (message.isUser && message.isTranslating) {
                        // Mostrar indicador de traducción
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Card(
                                modifier = Modifier.widthIn(max = 200.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = "Traduciendo...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    } else if (message.sentences.isEmpty()) {
                        // Mensaje sin frases (fallback)
                        MessageBubble(
                            message = message,
                            onClick = null,
                            onPlayAudio = null,
                            isSpeaking = false
                        )
                    } else {
                        // Mensaje con frases (usuario con traducción o DeepSeek)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Si es mensaje del usuario con traducción, mostrar primero el original en español
                            if (message.isUser && message.translatedText != null) {
                                val context = LocalContext.current
                                val fontSize = FontSizePreferences.getFontSize(context).sp
                                // Mostrar mensaje original en español (pequeño, arriba)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Card(
                                        modifier = Modifier.widthIn(max = 200.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = message.text,
                                            modifier = Modifier.padding(8.dp),
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = fontSize * 0.85f),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                            
                            // Mostrar frases (traducción al chino si es usuario, o respuesta de DeepSeek)
                            message.sentences.forEachIndexed { sentenceIndex, sentence ->
                                SentenceBubble(
                                    sentence = sentence,
                                    messageIndex = messageIndex,
                                    sentenceIndex = sentenceIndex,
                                    isUser = message.isUser,
                                    viewModel = viewModel,
                                    ttsManager = ttsManager,
                                    isTtsInitialized = isTtsInitialized,
                                    currentlySpeakingId = currentlySpeakingMessageId,
                                    onSpeakingChanged = { id -> currentlySpeakingMessageId = id },
                                    onShowTtsHelp = { showTtsHelp = true }
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        MessageBubble(
                            message = Message(
                                text = "正在输入...",
                                isUser = false
                            ),
                            isTyping = true
                        )
                    }
                }
            }
            
            // Banner de ayuda para TTS si no está disponible (dentro del LazyColumn)
            if (!isTtsInitialized && showTtsHelp) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TTS no disponible",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { showTtsHelp = false },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cerrar",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Para usar la función de audio, necesitas:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "IMPORTANTE para Xiaomi:\n" +
                                        "1. Instalar Google Text-to-Speech desde Play Store\n" +
                                        "2. Ir a Ajustes → Aplicaciones → Google Text-to-Speech → Activar\n" +
                                        "3. Descargar el paquete de idioma chino:\n" +
                                        "   Ajustes → Idioma e introducción → Síntesis de voz → Descargar idiomas → 中文 (简体)\n" +
                                        "4. Seleccionar Google TTS como motor predeterminado\n" +
                                        "5. Verificar permisos:\n" +
                                        "   - Ajustes → Aplicaciones → MandarinChat → Permisos\n" +
                                        "   - Ajustes → Aplicaciones → MandarinChat → Ahorro de batería → Sin restricciones\n" +
                                        "6. Si sigue sin funcionar, reiniciar el dispositivo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        // Reintentar inicialización
                                        android.util.Log.d("ChatScreen", "Reintentando inicialización de TTS...")
                                        ttsManager.initialize { success ->
                                            isTtsInitialized = success
                                            android.util.Log.d("ChatScreen", "Reintento: TTS inicializado: $success")
                                            if (success) {
                                                showTtsHelp = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reintentar")
                                }
                                Button(
                                    onClick = {
                                        try {
                                            // Intentar abrir ajustes de TTS (compatible con diferentes versiones de Android)
                                            val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                                                Intent("com.android.settings.TTS_SETTINGS")
                                            } else {
                                                Intent(Settings.ACTION_SETTINGS)
                                            }
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            android.util.Log.e("ChatScreen", "Error al abrir ajustes de TTS", e)
                                            // Si falla, intentar abrir ajustes generales
                                            try {
                                                val intent = Intent(Settings.ACTION_SETTINGS)
                                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                context.startActivity(intent)
                                            } catch (e2: Exception) {
                                                android.util.Log.e("ChatScreen", "Error al abrir ajustes generales", e2)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Ajustes")
                                }
                            }
                        }
                    }
                }
            }
        }
        
        // Mostrar error si existe
        error?.let { errorMessage ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.clearError() }) {
                        Text("Cerrar")
                    }
                }
            }
        }

        // Campo de entrada y botón de envío
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("用中文写消息...") },
                enabled = !isLoading,
                singleLine = false,
                maxLines = 4,
                shape = RoundedCornerShape(24.dp)
            )
            val isEnabled = messageText.isNotBlank() && !isLoading
            FloatingActionButton(
                onClick = {
                    if (isEnabled) {
                        viewModel.sendMessage(messageText)
                        messageText = ""
                    }
                },
                modifier = Modifier.size(56.dp),
                containerColor = if (isEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Enviar",
                    tint = if (isEnabled) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    }
                )
            }
        }
    }
}

@Composable
fun MessageBubble(
    message: Message,
    isTyping: Boolean = false,
    onClick: (() -> Unit)? = null,
    onPlayAudio: (() -> Unit)? = null,
    isSpeaking: Boolean = false
) {
    val context = LocalContext.current
    val fontSize = FontSizePreferences.getFontSize(context).sp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (message.isUser) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ),
            elevation = CardDefaults.cardElevation(
                defaultElevation = if (onClick != null) 4.dp else 0.dp
            )
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (onClick != null) {
                                Modifier.clickable { onClick() }
                            } else {
                                Modifier
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = message.text,
                        modifier = Modifier
                            .weight(1f)
                            .padding(12.dp),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize),
                        color = if (message.isUser) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    
                    // Botón de audio solo para mensajes de DeepSeek
                    if (onPlayAudio != null && !message.isUser) {
                        IconButton(
                            onClick = onPlayAudio,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = if (isSpeaking) "Detener audio" else "Reproducir audio",
                                tint = if (isSpeaking) {
                                    MaterialTheme.colorScheme.error
                                } else if (message.isUser) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SentenceBubble(
    sentence: com.example.mandarinchat.data.Sentence,
    messageIndex: Int,
    sentenceIndex: Int,
    isUser: Boolean,
    viewModel: ChatViewModel,
    ttsManager: TtsManager,
    isTtsInitialized: Boolean,
    currentlySpeakingId: String?,
    onSpeakingChanged: (String?) -> Unit,
    onShowTtsHelp: () -> Unit = {}
) {
    val context = LocalContext.current
    val sentenceId = "${messageIndex}_${sentenceIndex}"
    val isSpeaking = currentlySpeakingId == sentenceId
    val fontSize = FontSizePreferences.getFontSize(context).sp
    // Leer el factor directamente para que se actualice cuando cambien las preferencias
    val lineWidthFactor = LineWidthPreferences.getLineWidthFactor(context)
    
    // Dividir la frase por varios separadores si tiene más de 15 caracteres
    // Separadores: comas (，,), punto y coma (；, ;), puntos (。), exclamación (！, !), 
    //              interrogación (？, ?), tres puntos seguidos (... o 。。。), símbolo ~
    val parts = remember(sentence.text) {
        val text = sentence.text.trim()
        // Patrón regex para detectar separadores:
        // - Tres puntos seguidos (... o 。。。) - debe ir primero para que no se capturen puntos individuales
        // - Separadores individuales: comas, punto y coma, puntos, exclamación, interrogación, ~
        val separatorPattern = Regex("(\\.\\.\\.|。。。|[,，;；。!！?？~～])")
        
        if (text.length > 15 && separatorPattern.containsMatchIn(text)) {
            // Dividir manteniendo los separadores
            val matches = separatorPattern.findAll(text)
            val partsList = mutableListOf<Pair<String, String>>() // (texto, separador)
            var lastIndex = 0
            
            matches.forEach { match ->
                val partText = text.substring(lastIndex, match.range.first).trim()
                val separator = match.value
                
                if (partText.isNotEmpty()) {
                    partsList.add(Pair(partText, separator))
                }
                lastIndex = match.range.last + 1
            }
            
            // Agregar el texto restante después del último separador
            if (lastIndex < text.length) {
                val remainingText = text.substring(lastIndex).trim()
                if (remainingText.isNotEmpty()) {
                    partsList.add(Pair(remainingText, ""))
                }
            }
            
            // Si no se encontraron partes válidas, devolver la frase completa
            if (partsList.isEmpty()) {
                listOf(Pair(text, ""))
            } else {
                partsList
            }
        } else {
            listOf(Pair(text, ""))
        }
    }
    
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column {
                // Mostrar cada parte con sus propios botones de reproducir
                parts.forEachIndexed { partIndex, partData ->
                    val (partText, separator) = partData
                    val partId = "${sentenceId}_part_$partIndex"
                    val isPartSpeaking = currentlySpeakingId == partId
                    // Texto completo incluyendo el separador para mostrar
                    val displayText = if (separator.isNotEmpty()) "$partText$separator" else partText
                    // Texto para reproducir (sin separador para TTS)
                    val textToSpeak = partText
                    
                    if (partIndex > 0) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Obtener palabras agrupadas para facilitar el wrapping y alineación
                            val words = remember(partText) {
                                if (TextUtils.isChinese(partText)) {
                                    PinyinUtils.getWordsWithPinyin(partText)
                                } else {
                                    emptyList()
                                }
                            }
                            
                            // Texto chino con pinyin alineado verticalmente
                            if (words.isNotEmpty()) {
                                // Usar BoxWithConstraints para obtener el ancho disponible
                                BoxWithConstraints(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val density = LocalDensity.current
                                    val maxAvailableWidth = with(density) {
                                        constraints.maxWidth.toDp() - 50.dp // Margen conservador para padding
                                    }
                                    
                                    // Calcular ancho estimado por carácter fuera del remember
                                    val estimatedCharWidth = with(density) {
                                        (fontSize.value * 1.3f + 6f).toDp()
                                    }
                                    
                                    // Dividir palabras en filas usando el porcentaje configurado del ancho disponible
                                    val wordRows = remember(words, maxAvailableWidth, estimatedCharWidth, lineWidthFactor) {
                                        if (words.isEmpty() || maxAvailableWidth <= 0.dp) {
                                            listOf(words)
                                        } else {
                                            // Usar el porcentaje configurado del ancho disponible
                                            val targetWidth = maxAvailableWidth * lineWidthFactor
                                            val paddingBetweenWords = 8.dp
                                            
                                            // Calcular aproximadamente cuántos caracteres caben en el porcentaje del ancho
                                            val estimatedMaxCharsPerLine = ((targetWidth.value - paddingBetweenWords.value) / (estimatedCharWidth.value + paddingBetweenWords.value)).toInt()
                                            val maxCharsPerLine = maxOf(4, estimatedMaxCharsPerLine) // Mínimo 4 caracteres por línea
                                            
                                            val rows = mutableListOf<List<Pair<String, String>>>()
                                            var currentRow = mutableListOf<Pair<String, String>>()
                                            var currentCharCount = 0
                                            
                                            words.forEach { wordPair ->
                                                val (word, _) = wordPair
                                                
                                                // Si agregar esta palabra excede el límite calculado y ya hay palabras en la fila, nueva línea
                                                if (currentCharCount + word.length > maxCharsPerLine && currentRow.isNotEmpty()) {
                                                    rows.add(currentRow)
                                                    currentRow = mutableListOf()
                                                    currentCharCount = 0
                                                }
                                                
                                                currentRow.add(wordPair)
                                                currentCharCount += word.length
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
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        wordRows.forEachIndexed { rowIndex, rowWords ->
                                            // Cada fila contiene palabras completas
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .wrapContentHeight(),
                                                horizontalArrangement = Arrangement.Start,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                rowWords.forEachIndexed { wordIndex, wordPair ->
                                                    val (word, wordPinyin) = wordPair
                                                    // ID único para esta palabra (incluye fila para evitar duplicados)
                                                    val wordId = "${partId}_row_${rowIndex}_word_$wordIndex"
                                                    val isWordSpeaking = currentlySpeakingId == wordId
                                                    
                                                    // Mostrar cada palabra como una unidad clickeable
                                                    Column(
                                                        modifier = Modifier
                                                            .padding(horizontal = 3.dp)
                                                            .clickable(
                                                                enabled = isTtsInitialized,
                                                                onClick = {
                                                                    if (isTtsInitialized) {
                                                                        // Si esta palabra ya está sonando, detener
                                                                        if (isWordSpeaking) {
                                                                            ttsManager.stop()
                                                                            onSpeakingChanged(null)
                                                                        } else {
                                                                            // Detener cualquier audio actual y reproducir esta palabra
                                                                            ttsManager.stop()
                                                                            onSpeakingChanged(wordId)
                                                                            ttsManager.speak(word) {
                                                                                onSpeakingChanged(null)
                                                                            }
                                                                        }
                                                                    } else {
                                                                        // Mostrar ayuda si el TTS no está disponible
                                                                        onShowTtsHelp()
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
                                                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = fontSize),
                                                                    color = if (isWordSpeaking) {
                                                                        // Resaltar cuando está sonando - amarillo para ambos bocadillos
                                                                        Color(0xFFFFEB3B)
                                                                    } else if (isUser) {
                                                                        MaterialTheme.colorScheme.onPrimary
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                                    },
                                                                    textAlign = TextAlign.Center
                                                                )
                                                            }
                                                        }
                                                        // Pinyin debajo de todos los caracteres de la palabra
                                                        Text(
                                                            text = wordPinyin,
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontSize = fontSize * 0.7f
                                                            ),
                                                            color = if (isWordSpeaking) {
                                                                // Resaltar cuando está sonando - amarillo para ambos bocadillos
                                                                Color(0xFFFFEB3B).copy(alpha = 0.95f)
                                                            } else if (isUser) {
                                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                            },
                                                            textAlign = TextAlign.Center,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Visible
                                                        )
                                                    }
                                                }
                                                // Mostrar el separador solo en la última fila
                                                if (rowIndex == wordRows.size - 1 && separator.isNotEmpty()) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 2.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        Text(
                                                            text = separator,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = fontSize),
                                                            color = if (isUser) {
                                                                MaterialTheme.colorScheme.onPrimary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            textAlign = TextAlign.Center
                                                        )
                                                        // Espacio vacío para mantener alineación
                                                        val spacerHeight = with(density) {
                                                            (fontSize * 0.7f).toDp()
                                                        }
                                                        Spacer(modifier = Modifier.height(spacerHeight))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Si no hay pinyin, mostrar texto normal
                                Text(
                                    text = displayText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = fontSize),
                                    color = if (isUser) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    
                        // Botón de TTS - usa preferencias del usuario
                        IconButton(
                            onClick = {
                                if (isTtsInitialized) {
                                    val currentId = if (parts.size > 1) partId else sentenceId
                                    val isCurrentlySpeaking = currentlySpeakingId == currentId || (parts.size == 1 && isSpeaking)
                                    
                                    if (isCurrentlySpeaking) {
                                        ttsManager.stop()
                                        onSpeakingChanged(null)
                                    } else {
                                        onSpeakingChanged(currentId)
                                        // Si hay múltiples partes, reproducir solo esta parte; si no, la frase completa
                                        val textToPlay = if (parts.size > 1) textToSpeak else sentence.text
                                        ttsManager.speak(textToPlay) {
                                            onSpeakingChanged(null)
                                        }
                                    }
                                } else {
                                    // Mostrar ayuda si el TTS no está disponible
                                    onShowTtsHelp()
                                }
                            },
                            modifier = Modifier.size(40.dp),
                            enabled = true // Siempre habilitado para poder mostrar ayuda
                        ) {
                            val currentId = if (parts.size > 1) partId else sentenceId
                            val isCurrentlySpeaking = currentlySpeakingId == currentId || (parts.size == 1 && isSpeaking)
                            
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = if (isTtsInitialized) {
                                    if (isCurrentlySpeaking) "Detener audio" else "Reproducir audio"
                                } else {
                                    "TTS no disponible"
                                },
                                tint = if (!isTtsInitialized) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                } else if (isCurrentlySpeaking) {
                                    MaterialTheme.colorScheme.error
                                } else if (isUser) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        
                        // Botón de detalle - para mensajes de DeepSeek o mensajes traducidos del usuario (texto en chino)
                        if (!isUser || TextUtils.isChinese(partText)) {
                            val detailKey = "${messageIndex}_${sentenceIndex}_$partIndex"
                            val detailExplanation by viewModel.detailExplanations.collectAsStateWithLifecycle()
                            val detailLoading by viewModel.detailLoadingStates.collectAsStateWithLifecycle()
                            val detailVisible by viewModel.detailVisibility.collectAsStateWithLifecycle()
                            
                            val isLoadingDetail = detailLoading[detailKey] ?: false
                            val explanation = detailExplanation[detailKey]
                            val isVisible = detailVisible[detailKey] ?: false
                            
                            // Colores del botón según si es usuario o no
                            val iconTint = if (isUser) {
                                if (explanation != null) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                                }
                            } else {
                                if (explanation != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            }
                            
                            IconButton(
                                onClick = {
                                    viewModel.requestDetailExplanation(messageIndex, sentenceIndex, partIndex, partText)
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                if (isLoadingDetail) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = if (isUser) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                } else if (explanation != null) {
                                    // Mostrar icono de expandir/colapsar
                                    Icon(
                                        imageVector = if (isVisible) {
                                            Icons.Default.KeyboardArrowUp
                                        } else {
                                            Icons.Default.KeyboardArrowDown
                                        },
                                        contentDescription = if (isVisible) "Ocultar detalle" else "Mostrar detalle",
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Solicitar detalle",
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    
                    // Mostrar explicación detallada justo debajo de esta parte si está visible
                    // (para mensajes de DeepSeek o mensajes traducidos del usuario)
                    if (!isUser || TextUtils.isChinese(partText)) {
                        val detailKey = "${messageIndex}_${sentenceIndex}_$partIndex"
                        val detailExplanations by viewModel.detailExplanations.collectAsStateWithLifecycle()
                        val detailVisibility by viewModel.detailVisibility.collectAsStateWithLifecycle()
                        val detailExplanation = detailExplanations[detailKey]
                        val isDetailVisible = detailVisibility[detailKey] ?: false
                        
                        if (detailExplanation != null && isDetailVisible) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                            Text(
                                text = parseMarkdownText(detailExplanation),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = fontSize * 0.85f),
                                color = if (isUser) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                lineHeight = MaterialTheme.typography.bodySmall.lineHeight * 1.2
                            )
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
private fun parseMarkdownText(text: String): AnnotatedString {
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

