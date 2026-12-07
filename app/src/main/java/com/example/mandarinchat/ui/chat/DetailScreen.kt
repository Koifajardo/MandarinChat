package com.example.mandarinchat.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import com.example.mandarinchat.data.Message
import com.example.mandarinchat.preferences.FontSizePreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    viewModel: ChatViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fontSize = FontSizePreferences.getFontSize(context).sp
    val selectedMessage by viewModel.selectedMessage.collectAsStateWithLifecycle()
    val detailExplanations by viewModel.detailExplanations.collectAsStateWithLifecycle()
    val detailParts by viewModel.detailParts.collectAsStateWithLifecycle()
    val isLoadingDetail by viewModel.isLoadingDetail.collectAsStateWithLifecycle()

    selectedMessage?.let { message ->
        Dialog(onDismissRequest = onDismiss) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Header con botón de cerrar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Explicación Detallada",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Mensaje original del usuario (arriba)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Mensaje Original del Usuario (Chino)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = message.originalUserMessage ?: "",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Start
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Respuesta de DeepSeek que se va a explicar
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Respuesta de DeepSeek",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                textAlign = TextAlign.Start
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Explicaciones detalladas por cada parte (abajo)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = "Explicación en Español",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            if (isLoadingDetail && detailExplanations.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            } else {
                                // Mostrar cada parte con su explicación
                                detailParts.forEachIndexed { index, (partText, separator) ->
                                    val partKey = "part_$index"
                                    val explanation = detailExplanations[partKey]
                                    val displayText = if (separator.isNotEmpty()) "$partText$separator" else partText
                                    
                                    if (index > 0) {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    
                                    // Parte del texto
                                    Text(
                                        text = displayText,
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    
                                    // Explicación de la parte
                                    if (explanation != null) {
                                        Text(
                                            text = parseMarkdownText(explanation),
                                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize * 0.9f),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Start,
                                            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.2
                                        )
                                    } else {
                                        // Mostrar indicador de carga para esta parte específica
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    }
                                }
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

