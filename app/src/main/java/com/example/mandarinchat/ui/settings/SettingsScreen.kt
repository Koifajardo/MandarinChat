package com.example.mandarinchat.ui.settings

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.mandarinchat.preferences.TtsPreferences
import com.example.mandarinchat.preferences.FontSizePreferences
import com.example.mandarinchat.preferences.AiRolePreferences
import com.example.mandarinchat.preferences.LineWidthPreferences
import com.example.mandarinchat.preferences.TencentVoicePreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    // "Atrás" del sistema vuelve al chat
    BackHandler { onBack() }

    val context = LocalContext.current
    var ttsMode by remember { 
        mutableStateOf(TtsPreferences.getTtsMode(context)) 
    }
    var fontSize by remember {
        mutableStateOf(FontSizePreferences.getFontSizeEnum(context))
    }
    var aiRole by remember {
        mutableStateOf(AiRolePreferences.getAiRole(context))
    }
    var lineWidthPercent by remember {
        mutableStateOf(LineWidthPreferences.getLineWidthPercent(context))
    }
    var showDialog by remember { mutableStateOf(false) }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configuración") },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Configuración de TTS",
                style = MaterialTheme.typography.headlineSmall
            )
            
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Motor de Texto a Voz",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Text(
                        text = "Elige cómo quieres que se genere el audio:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Opción Tencent Cloud TTS
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tencent Cloud TTS (Alta calidad)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Síntesis de voz de alta calidad usando Tencent Cloud. Requiere configuración de credenciales. Múltiples voces femeninas disponibles.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = ttsMode == "tencent",
                            onClick = {
                                ttsMode = "tencent"
                                TtsPreferences.setTtsMode(context, "tencent")
                            }
                        )
                    }
                    
                    // Selector de voces de Tencent (solo visible cuando Tencent está seleccionado)
                    if (ttsMode == "tencent") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Seleccionar Voz Femenina",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                
                                var selectedVoice by remember {
                                    mutableStateOf(TencentVoicePreferences.getTencentVoice(context))
                                }
                                
                                TencentVoicePreferences.TencentVoice.values().forEach { voice ->
                                    if (voice != TencentVoicePreferences.TencentVoice.values().first()) {
                                        Divider(modifier = Modifier.padding(vertical = 4.dp))
                                    }
                                    
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = voice.displayName,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                text = voice.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                            )
                                        }
                                        RadioButton(
                                            selected = selectedVoice == voice,
                                            onClick = {
                                                selectedVoice = voice
                                                TencentVoicePreferences.setTencentVoice(context, voice)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 8.dp))
                    
                    // Opción Online (por defecto)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TTS Online (con caché)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Descarga el audio desde APIs online y lo guarda localmente. Funciona offline después de la primera descarga de cada frase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = ttsMode == "online",
                            onClick = {
                                ttsMode = "online"
                                TtsPreferences.setTtsMode(context, "online")
                            }
                        )
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 8.dp))
                    
                    // Opción ONNX Runtime (Alta calidad offline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ONNX Runtime (Alta calidad offline)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Síntesis de voz offline usando modelos ONNX de alta calidad. Requiere modelo ONNX en assets/.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = ttsMode == "onnx",
                            onClick = {
                                ttsMode = "onnx"
                                TtsPreferences.setTtsMode(context, "onnx")
                            }
                        )
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 8.dp))
                    
                    // Opción Enhanced System TTS (Mejor calidad)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enhanced System TTS (Mejor calidad)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Usa el motor TTS nativo del dispositivo con configuración optimizada para mejor calidad de voz.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = ttsMode == "enhanced",
                            onClick = {
                                ttsMode = "enhanced"
                                TtsPreferences.setTtsMode(context, "enhanced")
                            }
                        )
                    }
                    
                }
            }
            
            // Configuración de Rol de IA
            Text(
                text = "Personalidad de la IA",
                style = MaterialTheme.typography.headlineSmall
            )
            
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Rol de la IA",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Text(
                        text = "Elige la personalidad con la que quieres conversar:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Listar todos los roles disponibles
                    AiRolePreferences.AiRole.values().forEach { role ->
                        if (role != AiRolePreferences.AiRole.values().first()) {
                            Divider(modifier = Modifier.padding(vertical = 4.dp))
                        }
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = role.displayName,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                if (role.age > 0) {
                                    Text(
                                        text = "${role.age} años - ${role.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = role.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            RadioButton(
                                selected = aiRole == role,
                                onClick = {
                                    aiRole = role
                                    AiRolePreferences.setAiRole(context, role)
                                }
                            )
                        }
                    }
                }
            }
            
            // Configuración de Tamaño de Fuente
            Text(
                text = "Tamaño de Fuente",
                style = MaterialTheme.typography.headlineSmall
            )
            
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Tamaño del Texto",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Text(
                        text = "Ajusta el tamaño de la fuente en los mensajes:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Opción Pequeño
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Pequeño",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 12.sp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aa",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = fontSize == FontSizePreferences.FontSize.SMALL,
                            onClick = {
                                fontSize = FontSizePreferences.FontSize.SMALL
                                FontSizePreferences.setFontSize(context, FontSizePreferences.FontSize.SMALL)
                            }
                        )
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 4.dp))
                    
                    // Opción Medio
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Medio",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aa",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = fontSize == FontSizePreferences.FontSize.MEDIUM,
                            onClick = {
                                fontSize = FontSizePreferences.FontSize.MEDIUM
                                FontSizePreferences.setFontSize(context, FontSizePreferences.FontSize.MEDIUM)
                            }
                        )
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 4.dp))
                    
                    // Opción Grande
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Grande",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aa",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 20.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = fontSize == FontSizePreferences.FontSize.LARGE,
                            onClick = {
                                fontSize = FontSizePreferences.FontSize.LARGE
                                FontSizePreferences.setFontSize(context, FontSizePreferences.FontSize.LARGE)
                            }
                        )
                    }
                    
                    Divider(modifier = Modifier.padding(vertical = 4.dp))
                    
                    // Opción Muy Grande
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Muy Grande",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 24.sp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aa",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 24.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = fontSize == FontSizePreferences.FontSize.EXTRA_LARGE,
                            onClick = {
                                fontSize = FontSizePreferences.FontSize.EXTRA_LARGE
                                FontSizePreferences.setFontSize(context, FontSizePreferences.FontSize.EXTRA_LARGE)
                            }
                        )
                    }
                }
            }
            
            // Configuración de Ancho de Línea
            Text(
                text = "Ancho de Línea",
                style = MaterialTheme.typography.headlineSmall
            )
            
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Porcentaje de Ancho de Línea",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Text(
                        text = "Ajusta el ancho máximo de cada línea de texto chino (30% - 100%):",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Slider para ajustar el porcentaje
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "30%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(40.dp)
                        )
                        
                        Slider(
                            value = lineWidthPercent.toFloat(),
                            onValueChange = { newValue ->
                                val percent = ((newValue / 5f).roundToInt() * 5).coerceIn(30, 100) // Redondear a múltiplos de 5
                                lineWidthPercent = percent
                                LineWidthPreferences.setLineWidthPercent(context, percent)
                            },
                            valueRange = 30f..100f,
                            steps = 13, // 14 valores posibles: 30, 35, 40, 45, ..., 100
                            modifier = Modifier.weight(1f)
                        )
                        
                        Text(
                            text = "100%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(50.dp)
                        )
                    }
                    
                    // Mostrar el valor actual
                    Text(
                        text = "Valor actual: ${lineWidthPercent}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            
            // Información adicional
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ℹ️ Información",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "• TTS Online: Descarga audio desde APIs y lo guarda en caché local\n" +
                                "• ONNX Runtime: Síntesis offline de alta calidad usando modelos ONNX\n" +
                                "• Enhanced System TTS: Usa el motor nativo del dispositivo con mejor calidad\n" +
                                "• Todos funcionan offline después de la primera descarga/instalación",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

