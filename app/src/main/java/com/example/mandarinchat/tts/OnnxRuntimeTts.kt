package com.example.mandarinchat.tts

import android.content.Context
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import ai.onnxruntime.*
import kotlinx.coroutines.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * TTS usando ONNX Runtime para síntesis de voz offline de alta calidad
 * Requiere un modelo ONNX en assets/onnx_tts_model.onnx
 */
class OnnxRuntimeTts(private val context: Context) {
    private val TAG = "OnnxRuntimeTts"
    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var isInitialized = false
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    // MeloTTS usa 44100 Hz (alta calidad)
    private val SAMPLE_RATE = 44100
    
    // Modelo ONNX - necesita estar en assets/
    private val MODEL_PATH = "onnx_tts_model.onnx"
    private val TOKENS_PATH = "onnx_tokens.txt"
    private val LEXICON_PATH = "onnx_lexicon.txt"
    private val BAKER_MAPPER = "baker_mapper.json"
    
    // Mapeo de caracteres/tokens a IDs
    private val tokenToId = mutableMapOf<String, Int>()
    
    // Diccionario de caracteres chinos -> fonemas (desde lexicon.txt)
    private val charToPhonemes = mutableMapOf<String, List<String>>()
    
    // Diccionario pinyin -> fonemas (desde baker_mapper.json) - fallback
    private var pinyinDict: Map<String, List<String>>? = null
    private var symbolToId: Map<String, Int>? = null
    
    /**
     * Verifica si el modelo ONNX está disponible en assets
     */
    fun isModelAvailable(): Boolean {
        return try {
            // Intentar abrir el archivo
            val inputStream = context.assets.open(MODEL_PATH)
            val available = inputStream.available()
            inputStream.close()
            Log.d(TAG, "Modelo ONNX encontrado en assets: $MODEL_PATH (${available} bytes)")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Modelo ONNX no encontrado: $MODEL_PATH - ${e.message}")
            // Listar archivos disponibles en assets para debugging
            try {
                val assetFiles = context.assets.list("")
                Log.d(TAG, "Archivos en assets: ${assetFiles?.joinToString(", ") ?: "ninguno"}")
            } catch (e2: Exception) {
                Log.d(TAG, "No se pudieron listar archivos en assets: ${e2.message}")
            }
            false
        }
    }
    
    fun initialize(onInit: (Boolean) -> Unit) {
        scope.launch {
            try {
                Log.d(TAG, "Inicializando ONNX Runtime TTS...")
                
                // Verificar si el modelo existe antes de intentar cargarlo
                if (!isModelAvailable()) {
                    Log.w(TAG, "Modelo ONNX no encontrado en assets/$MODEL_PATH")
                    Log.w(TAG, "ONNX Runtime TTS requiere un modelo .onnx")
                    Log.w(TAG, "Coloca el modelo en app/src/main/assets/$MODEL_PATH para usar ONNX Runtime TTS")
                    onInit(false)
                    return@launch
                }
                
                // Inicializar entorno ONNX Runtime
                ortEnv = OrtEnvironment.getEnvironment()
                
                // Cargar modelo ONNX de forma eficiente en memoria
                // Para modelos grandes, copiamos a un archivo temporal y lo cargamos desde ahí
                val modelFile = loadModelToFile(MODEL_PATH)
                if (modelFile == null || !modelFile.exists()) {
                    Log.w(TAG, "Error al cargar modelo ONNX desde assets")
                    onInit(false)
                    return@launch
                }
                
                // Crear sesión ONNX con optimizaciones
                val sessionOptions = OrtSession.SessionOptions()
                sessionOptions.setIntraOpNumThreads(4)
                sessionOptions.setInterOpNumThreads(4)
                sessionOptions.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                
                // Cargar modelo desde archivo (más eficiente en memoria que cargar todo en RAM)
                ortSession = ortEnv?.createSession(modelFile.absolutePath, sessionOptions)
                
                if (ortSession != null) {
                    // Cargar tokens.txt para mapeo de caracteres a IDs
                    loadTokens()
                    
                    // Cargar lexicon.txt para mapeo de caracteres chinos a fonemas
                    loadLexicon()
                    
                    // Cargar baker_mapper.json como fallback (opcional)
                    loadBakerMapper()
                    
                    isInitialized = true
                    Log.i(TAG, "✓ ONNX Runtime TTS inicializado correctamente")
                    Log.i(TAG, "  Modelo: $MODEL_PATH")
                    Log.i(TAG, "  Tokens cargados: ${tokenToId.size}")
                    Log.i(TAG, "  Lexicon cargado: ${charToPhonemes.size} caracteres")
                    Log.i(TAG, "  Pinyin dict (fallback): ${pinyinDict?.size ?: 0} entradas")
                    onInit(true)
                } else {
                    Log.e(TAG, "✗ No se pudo crear sesión ONNX")
                    onInit(false)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al inicializar ONNX Runtime TTS: ${e.message}", e)
                onInit(false)
            }
        }
    }
    
    suspend fun synthesize(text: String): ByteArray? = withContext(Dispatchers.Default) {
        if (!isInitialized || ortSession == null) {
            Log.e(TAG, "ONNX Runtime TTS no está inicializado")
            return@withContext null
        }
        
        try {
            Log.d(TAG, "Sintetizando texto con ONNX: ${text.take(30)}...")
            
            // Convertir texto a token IDs y tonos
            val tokenData = textToTokenIds(text)
            if (tokenData == null || tokenData.first.isEmpty()) {
                Log.w(TAG, "No se pudieron convertir caracteres a token IDs")
                return@withContext null
            }
            
            var tokenIds = tokenData.first
            var tones = tokenData.second
            
            // Para textos muy cortos, agregar más padding de tokens de silencio para ayudar al modelo
            // MeloTTS puede tener problemas con secuencias muy cortas
            if (tokenIds.size <= 6) {
                val silenceTokenId = tokenToId["_"] ?: 0
                val silenceTone = 0
                
                // Agregar más silencios al inicio y final para textos muy cortos
                val paddedTokenIds = mutableListOf<Int>()
                val paddedTones = mutableListOf<Int>()
                
                // 10 silencios al inicio (más padding para textos muy cortos)
                repeat(10) {
                    paddedTokenIds.add(silenceTokenId)
                    paddedTones.add(silenceTone)
                }
                
                // Tokens originales
                paddedTokenIds.addAll(tokenIds.toList())
                paddedTones.addAll(tones.toList())
                
                // 10 silencios al final
                repeat(10) {
                    paddedTokenIds.add(silenceTokenId)
                    paddedTones.add(silenceTone)
                }
                
                tokenIds = paddedTokenIds.toIntArray()
                tones = paddedTones.toIntArray()
                
                Log.d(TAG, "Texto muy corto detectado (<=6 tokens): agregado padding extenso de silencios. Tokens: ${tokenIds.size} (original: ${tokenData.first.size})")
            }
            
            Log.d(TAG, "Token IDs generados: ${tokenIds.size} tokens, ${tones.size} tonos")
            
            // Log detallado de los primeros tokens para debugging
            val firstTokensPreview = tokenIds.take(10).joinToString(", ")
            val firstTonesPreview = tones.take(10).joinToString(", ")
            Log.d(TAG, "Primeros 10 token IDs: $firstTokensPreview")
            Log.d(TAG, "Primeros 10 tonos: $firstTonesPreview")
            
            // Convertir los primeros tokens a símbolos para verificar
            val firstTokenSymbols = tokenIds.take(10).mapNotNull { id ->
                tokenToId.entries.find { it.value == id }?.key
            }.joinToString(" ")
            Log.d(TAG, "Primeros 10 símbolos: $firstTokenSymbols")
            
            // Preparar entrada para el modelo ONNX
            // El modelo MeloTTS espera una secuencia de token IDs
            val inputShape = longArrayOf(1, tokenIds.size.toLong())
            val tonesShape = longArrayOf(1, tones.size.toLong())
            
            // Crear tensor principal (x)
            // El modelo espera INT64, no INT32
            val inputTensor = try {
                val inputBuffer = ByteBuffer.allocateDirect(tokenIds.size * 8) // 8 bytes por Long
                inputBuffer.order(ByteOrder.nativeOrder())
                tokenIds.forEach { inputBuffer.putLong(it.toLong()) } // Convertir a Long
                inputBuffer.rewind()
                
                // Buscar el método que acepta (OrtEnvironment, ByteBuffer, LongArray, OnnxJavaType)
                // Este método especifica el tipo de datos explícitamente
                val method = OnnxTensor::class.java.getMethod(
                    "createTensor",
                    OrtEnvironment::class.java as Class<*>,
                    ByteBuffer::class.java as Class<*>,
                    LongArray::class.java as Class<*>,
                    OnnxJavaType::class.java as Class<*>
                )
                
                // Obtener OnnxJavaType.INT64 usando reflexión (el modelo espera INT64)
                val onnxJavaTypeClass = Class.forName("ai.onnxruntime.OnnxJavaType")
                val int64Field = onnxJavaTypeClass.getField("INT64")
                val int64Type = int64Field.get(null)
                
                method.invoke(null, ortEnv!!, inputBuffer, inputShape, int64Type) as OnnxTensor
                } catch (e: Exception) {
                Log.e(TAG, "Error al crear tensor principal con OnnxJavaType: ${e.message}", e)
                // Si falla, intentar método alternativo
                try {
                    // Método alternativo: usar IntBuffer en lugar de ByteBuffer
                    val intBuffer = IntBuffer.wrap(tokenIds)
                    val method = OnnxTensor::class.java.getMethod(
                        "createTensor",
                        OrtEnvironment::class.java as Class<*>,
                        IntBuffer::class.java as Class<*>,
                        LongArray::class.java as Class<*>
                    )
                    method.invoke(null, ortEnv!!, intBuffer, inputShape) as OnnxTensor
                } catch (e2: Exception) {
                    Log.e(TAG, "Error al crear tensor con IntBuffer: ${e2.message}", e2)
                    return@withContext null
                }
            }
            
            // Obtener información del modelo
            // En ONNX Runtime, necesitamos obtener los nombres de inputs de la sesión
            // Usar reflexión o el método correcto según la versión de ONNX Runtime
            val inputName = try {
                // Intentar obtener los nombres de inputs usando el método getInputNames()
                val getInputNamesMethod = ortSession!!.javaClass.getMethod("getInputNames")
                val inputNamesArray = getInputNamesMethod.invoke(ortSession!!)
                when (inputNamesArray) {
                    is Array<*> -> {
                        if (inputNamesArray.isNotEmpty() && inputNamesArray[0] is String) {
                            inputNamesArray[0] as String
                        } else {
                            "input"
                        }
                    }
                    is List<*> -> {
                        if (inputNamesArray.isNotEmpty() && inputNamesArray[0] is String) {
                            inputNamesArray[0] as String
                        } else {
                            "input"
                        }
                    }
                    else -> "input"
                }
            } catch (e: Exception) {
                // Si falla, usar nombre por defecto común en modelos ONNX
                Log.w(TAG, "No se pudo obtener input name mediante reflexión, usando 'input': ${e.message}")
                "input"
            }
            
            Log.d(TAG, "Input name detectado: $inputName")
            
            // El modelo VITS espera múltiples inputs según el error:
            // [x, x_length, noise_scale, length_scale, noise_scale_w, sid]
            // Crear todos los inputs necesarios
            val inputsMap = mutableMapOf<String, OnnxTensor>()
            
            // Input principal: x (token IDs)
            inputsMap["x"] = inputTensor
            
            // Función auxiliar para crear tensores escalares usando OnnxJavaType
            fun createScalarTensor(data: Any, shape: LongArray, javaType: Any): OnnxTensor {
                return try {
                    val buffer = when (data) {
                        is IntArray -> {
                            // Convertir Int a Long para INT64
                            val b = ByteBuffer.allocateDirect(8) // 8 bytes por Long
                            b.order(ByteOrder.nativeOrder())
                            b.putLong(data[0].toLong())
                            b.rewind()
                            b
                        }
                        is LongArray -> {
                            val b = ByteBuffer.allocateDirect(8) // 8 bytes por Long
                            b.order(ByteOrder.nativeOrder())
                            b.putLong(data[0])
                            b.rewind()
                            b
                        }
                        is FloatArray -> {
                            val b = ByteBuffer.allocateDirect(4)
                            b.order(ByteOrder.nativeOrder())
                            b.putFloat(data[0])
                            b.rewind()
                            b
                        }
                        else -> throw IllegalArgumentException("Tipo no soportado: ${data.javaClass}")
                    }
                    
                    // Usar método con OnnxJavaType para especificar el tipo explícitamente
                    val method = OnnxTensor::class.java.getMethod(
                        "createTensor",
                        OrtEnvironment::class.java as Class<*>,
                        ByteBuffer::class.java as Class<*>,
                        LongArray::class.java as Class<*>,
                        OnnxJavaType::class.java as Class<*>
                    )
                    method.invoke(null, ortEnv!!, buffer, shape, javaType) as OnnxTensor
                } catch (e: Exception) {
                    // Si falla, intentar con buffers específicos (IntBuffer, FloatBuffer)
                    try {
                        when (data) {
                            is IntArray -> {
                                val intBuffer = IntBuffer.wrap(data)
                                val method = OnnxTensor::class.java.getMethod(
                                    "createTensor",
                                    OrtEnvironment::class.java as Class<*>,
                                    IntBuffer::class.java as Class<*>,
                                    LongArray::class.java as Class<*>
                                )
                                method.invoke(null, ortEnv!!, intBuffer, shape) as OnnxTensor
                            }
                            is FloatArray -> {
                                val floatBuffer = FloatBuffer.wrap(data)
                                val method = OnnxTensor::class.java.getMethod(
                                    "createTensor",
                                    OrtEnvironment::class.java as Class<*>,
                                    FloatBuffer::class.java as Class<*>,
                                    LongArray::class.java as Class<*>
                                )
                                method.invoke(null, ortEnv!!, floatBuffer, shape) as OnnxTensor
                            }
                            else -> throw RuntimeException("Tipo no soportado: ${data.javaClass}")
                        }
                    } catch (e2: Exception) {
                        throw RuntimeException("No se pudo crear tensor escalar: ${e2.message}", e2)
                    }
                }
            }
            
            // Obtener OnnxJavaType usando reflexión
            val onnxJavaTypeClass = Class.forName("ai.onnxruntime.OnnxJavaType")
            val int64Type = onnxJavaTypeClass.getField("INT64").get(null) // El modelo espera INT64
            val floatType = onnxJavaTypeClass.getField("FLOAT").get(null)
            
            // Crear tensor de tonos (INT64 array)
            val tonesTensor = try {
                val tonesBuffer = ByteBuffer.allocateDirect(tones.size * 8) // 8 bytes por Long
                tonesBuffer.order(ByteOrder.nativeOrder())
                tones.forEach { tonesBuffer.putLong(it.toLong()) }
                tonesBuffer.rewind()
                
                val method = OnnxTensor::class.java.getMethod(
                    "createTensor",
                    OrtEnvironment::class.java as Class<*>,
                    ByteBuffer::class.java as Class<*>,
                    LongArray::class.java as Class<*>,
                    OnnxJavaType::class.java as Class<*>
                )
                val int64Type = onnxJavaTypeClass.getField("INT64").get(null)
                method.invoke(null, ortEnv!!, tonesBuffer, tonesShape, int64Type) as OnnxTensor
            } catch (e: Exception) {
                Log.e(TAG, "Error al crear tensor de tonos: ${e.message}", e)
                return@withContext null
            }
            inputsMap["tones"] = tonesTensor
            
            // Crear tensores escalares
            // x_lengths: longitud de la secuencia (INT64 - MeloTTS usa x_lengths, no x_length)
            val xLengthsTensor = createScalarTensor(intArrayOf(tokenIds.size), longArrayOf(1), int64Type)
            inputsMap["x_lengths"] = xLengthsTensor
            
            // noise_scale: parámetro de ruido (FLOAT)
            // Para textos muy cortos, aumentar noise_scale para generar más audio
            val noiseScale = if (tokenIds.size <= 6) {
                0.9f  // Textos muy cortos como "你好" - más agresivo
            } else {
                0.667f  // Valor estándar
            }
            val noiseScaleTensor = createScalarTensor(floatArrayOf(noiseScale), longArrayOf(1), floatType)
            inputsMap["noise_scale"] = noiseScaleTensor
            
            // length_scale: escala de longitud (FLOAT)
            // > 1.0 = más lento, < 1.0 = más rápido
            // Aumentar para todos los textos para hacer el habla más lenta y clara
            val lengthScale = if (tokenIds.size <= 6) {
                2.5f  // Textos muy cortos - mucho más lento para generar más audio
            } else {
                1.5f  // Textos normales - más lento para mejor claridad
            }
            val lengthScaleTensor = createScalarTensor(floatArrayOf(lengthScale), longArrayOf(1), floatType)
            inputsMap["length_scale"] = lengthScaleTensor
            
            Log.d(TAG, "Parámetros para ${tokenIds.size} tokens: noise_scale=$noiseScale, length_scale=$lengthScale")
            
            // noise_scale_w: escala de ruido para el vocoder (FLOAT)
            val noiseScaleWTensor = createScalarTensor(floatArrayOf(0.8f), longArrayOf(1), floatType)
            inputsMap["noise_scale_w"] = noiseScaleWTensor
            
            // sid: speaker ID (INT64)
            // MeloTTS ZH_EN: 
            // 0: ZH (Chino)
            // 1: EN (Inglés, si está disponible)
            val speakerId = 0
            val sidTensor = createScalarTensor(intArrayOf(speakerId), longArrayOf(1), int64Type)
            inputsMap["sid"] = sidTensor
            
            Log.d(TAG, "Ejecutando modelo MeloTTS con SID=$speakerId (ZH), noise=$noiseScale, length=$lengthScale")
            
            // Ejecutar el modelo con todos los inputs
            val outputs = ortSession!!.run(inputsMap)
            
            // Cerrar los tensores auxiliares
            tonesTensor.close()
            xLengthsTensor.close()
            noiseScaleTensor.close()
            lengthScaleTensor.close()
            noiseScaleWTensor.close()
            sidTensor.close()
            
            // Obtener información de la salida
            val outputNames = try {
                val getOutputNamesMethod = ortSession!!.javaClass.getMethod("getOutputNames")
                val names = getOutputNamesMethod.invoke(ortSession!!)
                when (names) {
                    is Array<*> -> names.mapNotNull { it as? String }
                    is List<*> -> names.mapNotNull { it as? String }
                    else -> emptyList()
                }
            } catch (e: Exception) {
                Log.w(TAG, "No se pudieron obtener nombres de salida: ${e.message}")
                emptyList()
            }
            
            Log.d(TAG, "Nombres de salida: ${outputNames.joinToString()}")
            
            // Intentar obtener el tensor de salida directamente
            val audioSamples = try {
                // Obtener el primer tensor de salida
                // OrtSession.Result tiene método get(String) o get(int)
                val outputTensor = try {
                    if (outputNames.isNotEmpty()) {
                        outputs.get(outputNames[0]) as? OnnxTensor
                    } else {
                        // Intentar obtener por índice
                        outputs.get(0) as? OnnxTensor
                    }
                } catch (e: Exception) {
                    // Si falla, intentar obtener el valor directamente
                    try {
                        val firstOutput = outputs[0]
                        if (firstOutput is OnnxTensor) {
                            firstOutput
                        } else {
                            null
                        }
                    } catch (e2: Exception) {
                        Log.w(TAG, "No se pudo obtener tensor de salida: ${e2.message}")
                        null
                    }
                }
                if (outputTensor != null) {
                    val tensorInfo = outputTensor.info
                    val shape = tensorInfo.shape
                    Log.d(TAG, "Forma del tensor de salida: ${shape.contentToString()}")
                    Log.d(TAG, "Tipo del tensor: ${tensorInfo.type}")
                    
                    // Obtener los datos del tensor - usar value directamente que es más confiable
                    val tensorValue = outputTensor.value
                    val audioData = when (tensorValue) {
                        is FloatArray -> {
                            Log.d(TAG, "Salida es FloatArray de ${tensorValue.size} elementos")
                            tensorValue
                        }
                        is Array<*> -> {
                            Log.d(TAG, "Salida es Array multidimensional, forma: ${shape.contentToString()}")
                            // El tensor tiene forma [1, 1, N] o similar
                            // Aplanar recursivamente el array para extraer todos los valores
                            fun flattenArray(arr: Any?): List<Float> {
                                return when (arr) {
                                    is FloatArray -> arr.toList()
                                    is Array<*> -> arr.flatMap { flattenArray(it) }
                                    is Float -> listOf(arr)
                                    else -> emptyList()
                                }
                            }
                            val flattened = flattenArray(tensorValue).toFloatArray()
                            Log.d(TAG, "Array aplanado a ${flattened.size} elementos")
                            flattened
                        }
                        else -> {
                            Log.e(TAG, "Formato de tensor inesperado: ${tensorValue.javaClass}")
                            null
                        }
                    }
                    
                    if (audioData != null) {
                        Log.d(TAG, "Audio extraído: ${audioData.size} muestras")
                        Log.d(TAG, "Rango de valores: min=${audioData.minOrNull()}, max=${audioData.maxOrNull()}")
                        
                        // Verificar distribución del audio para debugging
                        val nonZeroCount = audioData.count { kotlin.math.abs(it) > 0.001f }
                        Log.d(TAG, "Muestras no-cero: $nonZeroCount de ${audioData.size} (${String.format("%.1f", nonZeroCount * 100f / audioData.size)}%)")
                        
                        // Análisis detallado de las primeras muestras para detectar si hay audio útil con valores bajos
                        val firstSamplesCount = minOf(5000, audioData.size) // Analizar primeras 5000 muestras (~113ms)
                        var firstVeryLow = -1
                        var firstLow = -1
                        var firstMedium = -1
                        for (i in 0 until firstSamplesCount) {
                            val absVal = kotlin.math.abs(audioData[i])
                            if (firstVeryLow == -1 && absVal > 0.0001f) firstVeryLow = i
                            if (firstLow == -1 && absVal > 0.001f) firstLow = i
                            if (firstMedium == -1 && absVal > 0.01f) firstMedium = i
                        }
                        Log.d(TAG, "Análisis primeras ${firstSamplesCount} muestras:")
                        Log.d(TAG, "  Primera muestra > 0.0001: ${if (firstVeryLow >= 0) firstVeryLow else "ninguna"} (${if (firstVeryLow >= 0) firstVeryLow * 1000f / SAMPLE_RATE else 0f}ms)")
                        Log.d(TAG, "  Primera muestra > 0.001: ${if (firstLow >= 0) firstLow else "ninguna"} (${if (firstLow >= 0) firstLow * 1000f / SAMPLE_RATE else 0f}ms)")
                        Log.d(TAG, "  Primera muestra > 0.01: ${if (firstMedium >= 0) firstMedium else "ninguna"} (${if (firstMedium >= 0) firstMedium * 1000f / SAMPLE_RATE else 0f}ms)")
                        
                        // Usar umbral muy bajo para detectar el inicio real del audio
                        // Algunos modelos generan transiciones suaves que pueden tener valores bajos pero importantes
                        val threshold = 0.001f  // Umbral muy bajo para capturar cualquier actividad
                        var firstNonZero = -1
                        var lastNonZero = -1
                        for (i in audioData.indices) {
                            if (kotlin.math.abs(audioData[i]) > threshold) {
                                if (firstNonZero == -1) firstNonZero = i
                                lastNonZero = i
                            }
                        }
                        
                        Log.d(TAG, "Análisis de audio: primera muestra no-cero=$firstNonZero, última muestra no-cero=$lastNonZero")
                        Log.d(TAG, "Duración total: ${audioData.size} muestras = ${audioData.size / SAMPLE_RATE.toFloat()} segundos")
                        
                        // Análisis detallado de las últimas muestras para detectar si hay audio útil con valores bajos
                        val lastSamplesCount = minOf(5000, audioData.size) // Analizar últimas 5000 muestras (~113ms)
                        var lastVeryLow = -1
                        var lastLow = -1
                        var lastMedium = -1
                        for (i in audioData.size - 1 downTo audioData.size - lastSamplesCount) {
                            if (i < 0) break
                            val absVal = kotlin.math.abs(audioData[i])
                            if (lastVeryLow == -1 && absVal > 0.0001f) lastVeryLow = i
                            if (lastLow == -1 && absVal > 0.001f) lastLow = i
                            if (lastMedium == -1 && absVal > 0.01f) lastMedium = i
                        }
                        Log.d(TAG, "Análisis últimas ${lastSamplesCount} muestras:")
                        Log.d(TAG, "  Última muestra > 0.0001: ${if (lastVeryLow >= 0) lastVeryLow else "ninguna"} (${if (lastVeryLow >= 0) (audioData.size - lastVeryLow) * 1000f / SAMPLE_RATE else 0f}ms desde final)")
                        Log.d(TAG, "  Última muestra > 0.001: ${if (lastLow >= 0) lastLow else "ninguna"} (${if (lastLow >= 0) (audioData.size - lastLow) * 1000f / SAMPLE_RATE else 0f}ms desde final)")
                        Log.d(TAG, "  Última muestra > 0.01: ${if (lastMedium >= 0) lastMedium else "ninguna"} (${if (lastMedium >= 0) (audioData.size - lastMedium) * 1000f / SAMPLE_RATE else 0f}ms desde final)")
                        
                        // IMPORTANTE: NO recortar el inicio NI el final del audio de forma agresiva
                        // El modelo puede generar silencio inicial/final que forma parte del audio útil,
                        // o valores bajos que aún contienen información de frecuencia necesaria
                        // Usar un margen conservador solo para eliminar silencio completamente muerto
                        val silenceMarginEnd = (SAMPLE_RATE * 0.1f).toInt() // 100ms de margen al final (aumentado de 20ms)
                        
                        // Empezar siempre desde el inicio (0) para preservar TODO el audio generado
                        val trimmedStart = 0
                        
                        // Usar el último audio detectado con umbral muy bajo como referencia
                        // pero agregar un margen generoso para preservar posibles transiciones finales
                        val referenceEnd = maxOf(
                            lastNonZero,
                            lastLow.takeIf { it >= 0 } ?: -1,
                            lastVeryLow.takeIf { it >= 0 } ?: -1
                        )
                        
                        val trimmedEnd = if (referenceEnd >= 0) {
                            // Agregar margen generoso después del último audio útil detectado
                            minOf(referenceEnd + silenceMarginEnd, audioData.size - 1)
                        } else {
                            // Si no se detecta nada, preservar todo el audio
                            audioData.size - 1
                        }
                        // Solo recortar el final si hay MUCHO silencio (más de 200ms sin audio)
                        // De lo contrario, preservar todo el audio para no perder el final de las palabras
                        val maxSilenceAtEnd = (SAMPLE_RATE * 0.2f).toInt() // 200ms de silencio máximo permitido
                        val actualSilenceAtEnd = if (referenceEnd >= 0) {
                            audioData.size - 1 - referenceEnd
                        } else {
                            0
                        }
                        
                        val finalTrimmedEnd = if (actualSilenceAtEnd > maxSilenceAtEnd) {
                            // Solo recortar si hay más de 200ms de silencio
                            minOf(referenceEnd + silenceMarginEnd, audioData.size - 1)
                        } else {
                            // Preservar todo el audio si el silencio es menor a 200ms
                            audioData.size - 1
                        }
                        
                        val finalAudio = audioData.sliceArray(trimmedStart..finalTrimmedEnd)
                        Log.d(TAG, "Audio preservado: muestras $trimmedStart a $finalTrimmedEnd = ${finalAudio.size} muestras (${finalAudio.size / SAMPLE_RATE.toFloat()}s)")
                        Log.d(TAG, "Audio útil detectado: muestras ${firstNonZero} a ${lastNonZero} (${if (firstNonZero >= 0 && lastNonZero >= 0) lastNonZero - firstNonZero + 1 else 0} muestras de ${audioData.size} totales)")
                        Log.d(TAG, "Silencio al final detectado: ${actualSilenceAtEnd} muestras (${actualSilenceAtEnd * 1000f / SAMPLE_RATE}ms), ${if (actualSilenceAtEnd > maxSilenceAtEnd) "recortado" else "preservado"}")
                        
                        // Para textos muy cortos, verificar si el audio generado es suficiente
                        if (finalAudio.size < SAMPLE_RATE / 2) { // Menos de 0.5 segundos
                            Log.w(TAG, "⚠️ Audio muy corto para texto corto: ${finalAudio.size} muestras (${finalAudio.size / SAMPLE_RATE.toFloat()}s)")
                            val finalNonZeroCount = finalAudio.count { kotlin.math.abs(it) > 0.001f }
                            if (finalNonZeroCount < finalAudio.size / 10) {
                                Log.w(TAG, "⚠️ Muy pocas muestras no-cero: $finalNonZeroCount de ${finalAudio.size}")
                            }
                        }
                        
                        finalAudio
                    } else {
                        null
                    }
                } else {
                    // Fallback: usar outputs[0].value directamente
                    Log.d(TAG, "No se pudo obtener como OnnxTensor, usando outputs[0].value")
                    when (val outputValue = outputs[0].value) {
                        is FloatArray -> {
                            Log.d(TAG, "Salida es FloatArray de ${outputValue.size} elementos")
                            Log.d(TAG, "Rango de valores: min=${outputValue.minOrNull()}, max=${outputValue.maxOrNull()}")
                            outputValue
                        }
                        is Array<*> -> {
                            Log.d(TAG, "Salida es Array multidimensional")
                            // Función recursiva para aplanar
                            fun flattenArray(arr: Any?): List<Float> {
                                return when (arr) {
                                    is FloatArray -> arr.toList()
                                    is Array<*> -> arr.flatMap { flattenArray(it) }
                                    is Float -> listOf(arr)
                                    else -> emptyList()
                                }
                            }
                            val flattened = flattenArray(outputValue).toFloatArray()
                            Log.d(TAG, "Array aplanado a ${flattened.size} elementos")
                            Log.d(TAG, "Rango de valores: min=${flattened.minOrNull()}, max=${flattened.maxOrNull()}")
                            flattened
                        }
                        else -> {
                            Log.e(TAG, "Formato de salida inesperado: ${outputValue.javaClass}")
                            null
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al procesar salida del modelo: ${e.message}", e)
                null
            }
            
            if (audioSamples == null || audioSamples.isEmpty()) {
                Log.e(TAG, "Audio vacío o nulo generado")
                inputTensor.close()
                try {
                    (outputs as? AutoCloseable)?.close()
                } catch (e: Exception) {
                    // Ignorar si no tiene método close
                }
                return@withContext null
            }
            
            // Normalizar y aplicar ganancia para aumentar el volumen
            // Los modelos VITS suelen devolver valores en rango [-1, 1] pero a veces muy pequeños
            val minVal = audioSamples.minOrNull() ?: 0f
            val maxVal = audioSamples.maxOrNull() ?: 0f
            val absMax = maxOf(kotlin.math.abs(minVal), kotlin.math.abs(maxVal))
            Log.d(TAG, "Rango de audio original: [$minVal, $maxVal], absMax: $absMax")
            
            // Detectar si el audio es extremadamente silencioso (valores muy bajos)
            // Esto puede ocurrir con textos largos o ciertos parámetros del modelo
            val targetLevel = 0.95f
            val gain = when {
                // Audio extremadamente silencioso (< 0.001) - aplicar ganancia muy alta
                absMax < 0.001f && absMax > 0.000001f -> {
                    val calculatedGain = targetLevel / absMax
                    // Limitar ganancia máxima a 50000x para evitar overflow, pero permitir valores altos
                    minOf(calculatedGain, 50000f)
                }
                // Audio muy silencioso (0.001 a 0.01) - aplicar ganancia alta
                absMax < 0.01f && absMax >= 0.001f -> {
                    val calculatedGain = targetLevel / absMax
                    minOf(calculatedGain, 100f)
                }
                // Audio moderadamente silencioso (0.01 a 0.95) - normalizar a targetLevel
                absMax < targetLevel && absMax >= 0.01f -> {
                    targetLevel / absMax
                }
                // Audio ya en nivel adecuado
                else -> 1f
            }
            
            if (gain > 1f) {
                val effectiveGain = if (gain > 100f) {
                    Log.w(TAG, "⚠️ Audio extremadamente silencioso (absMax=$absMax), aplicando ganancia alta de ${String.format("%.0f", gain)}x")
                    gain
                } else if (gain > 10f) {
                    Log.w(TAG, "⚠️ Audio muy silencioso (absMax=$absMax), aplicando ganancia de ${String.format("%.1f", gain)}x")
                    gain
                } else {
                    Log.d(TAG, "Aplicando ganancia moderada de ${String.format("%.2f", gain)}x")
                    gain
                }
                
                for (i in audioSamples.indices) {
                    audioSamples[i] *= effectiveGain
                }
                
                // Recalcular después de aplicar ganancia
                val newMin = audioSamples.minOrNull() ?: 0f
                val newMax = audioSamples.maxOrNull() ?: 0f
                val newAbsMax = maxOf(kotlin.math.abs(newMin), kotlin.math.abs(newMax))
                Log.d(TAG, "Rango después de ganancia: [$newMin, $newMax], absMax: $newAbsMax")
                
                // Si después de la ganancia todavía está muy bajo, aplicar normalización directa
                if (newAbsMax < 0.1f && absMax > 0f) {
                    val normalizationGain = targetLevel / newAbsMax
                    Log.w(TAG, "⚠️ Aplicando normalización adicional de ${String.format("%.2f", normalizationGain)}x para alcanzar nivel audible")
                    for (i in audioSamples.indices) {
                        audioSamples[i] *= normalizationGain
                    }
                }
            } else {
                Log.d(TAG, "No se aplica ganancia (absMax=$absMax)")
            }
            
            // Agregar padding de silencio al inicio y final para evitar que MediaPlayer corte el audio
            // MediaPlayer puede saltar silencios al inicio/final, así que agregamos padding explícito
            // Usar más padding al final para asegurar que el último carácter (como "ni") se escuche completo
            val paddingStartMs = if (audioSamples.size < SAMPLE_RATE) {
                150f // 150ms para textos muy cortos (< 1 segundo)
            } else {
                100f  // 100ms para textos normales
            }
            val paddingEndMs = if (audioSamples.size < SAMPLE_RATE) {
                200f // 200ms al final para textos muy cortos
            } else {
                150f  // 150ms al final para textos normales (más que al inicio)
            }
            val paddingStartSamples = (SAMPLE_RATE * paddingStartMs / 1000f).toInt()
            val paddingEndSamples = (SAMPLE_RATE * paddingEndMs / 1000f).toInt()
            val paddedSamples = FloatArray(audioSamples.size + paddingStartSamples + paddingEndSamples)
            
            // Copiar audio recortado con padding de silencio (0.0f) al inicio y más padding al final
            audioSamples.copyInto(paddedSamples, paddingStartSamples)
            
            Log.d(TAG, "Audio con padding: ${audioSamples.size} muestras + ${paddingStartSamples} muestras inicio (${paddingStartMs}ms) + ${paddingEndSamples} muestras final (${paddingEndMs}ms) = ${paddedSamples.size} muestras totales")
            
            // Convertir FloatArray a ByteArray (PCM 16-bit)
            val pcmBytes = ByteArray(paddedSamples.size * 2)
            val buffer = ByteBuffer.wrap(pcmBytes)
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            
            var clippedCount = 0
            paddedSamples.forEach { sample ->
                // Asegurar que esté en rango [-1, 1] después de aplicar ganancia
                val clamped = sample.coerceIn(-1f, 1f)
                if (sample != clamped) clippedCount++
                // Convertir a 16-bit PCM (rango: -32768 a 32767)
                val sample16 = (clamped * 32767f).toInt().coerceIn(-32768, 32767)
                buffer.putShort(sample16.toShort())
            }
            
            if (clippedCount > 0) {
                Log.w(TAG, "$clippedCount muestras fueron recortadas durante la conversión (${String.format("%.1f", clippedCount * 100f / paddedSamples.size)}%)")
            }
            
            inputTensor.close()
            try {
                (outputs as? AutoCloseable)?.close()
            } catch (e: Exception) {
                // Ignorar si no tiene método close
            }
            
            Log.i(TAG, "✓ Audio generado: ${pcmBytes.size} bytes (${paddedSamples.size} muestras con padding de ${paddingStartMs}ms inicio/${paddingEndMs}ms final)")
            return@withContext pcmBytes
            
        } catch (e: Exception) {
            Log.e(TAG, "Error al sintetizar con ONNX: ${e.message}", e)
            null
        }
    }
    
    /**
     * Convierte texto chino a una secuencia de token IDs y tonos usando el mapeo cargado
     * Retorna un Pair con (tokenIds, tones)
     */
    private fun textToTokenIds(text: String): Pair<IntArray, IntArray>? {
        try {
            // Limpiar texto
            val cleanText = text.replace(Regex("[*_`]"), "")
                .replace(Regex("\\[.*?\\]"), "")
                .replace(Regex("\\(.*?\\)"), "")
                .trim()
            
            if (cleanText.isEmpty()) return null
            
            // Detectar si hay caracteres chinos
            val hasChinese = cleanText.any { it.code in 0x4E00..0x9FFF }
            if (!hasChinese) {
                Log.d(TAG, "Texto no contiene caracteres chinos")
                return null
            }
            
            val tokenIds = mutableListOf<Int>()
            val tones = mutableListOf<Int>()
            val silenceTokenId = tokenToId["_"] ?: 0
            
            // Si tenemos tokens cargados, usarlos
            if (tokenToId.isNotEmpty()) {
                // Configurar formato de pinyin (sin tono, minúsculas)
                val pinyinFormat = HanyuPinyinOutputFormat().apply {
                    caseType = HanyuPinyinCaseType.LOWERCASE
                    toneType = HanyuPinyinToneType.WITHOUT_TONE
                    vCharType = HanyuPinyinVCharType.WITH_V
                }
                
                // Agregar un pequeño padding de silencio al inicio para dar contexto al modelo
                // Esto ayuda a que el modelo genere correctamente el primer carácter
                val initialSilenceCount = 2  // 2 tokens de silencio al inicio (~20-40ms)
                repeat(initialSilenceCount) {
                    tokenIds.add(silenceTokenId)
                    tones.add(0)
                }
                
                // Convertir cada carácter chino a fonemas usando lexicon.txt
                var isFirstChar = true
                for (char in cleanText) {
                    val charStr = char.toString()
                    
                    // Si es un carácter chino, usar lexicon.txt para obtener fonemas
                    if (char.code in 0x4E00..0x9FFF) {
                        // Primero intentar usar lexicon.txt (mapeo directo carácter -> fonemas)
                        val phonemes = charToPhonemes[charStr]
                        if (phonemes != null && phonemes.isNotEmpty()) {
                            // MeloTTS tiene formato: fonema1 fonema2 ... tono1 tono2 ...
                            // Separar fonemas de tonos (los tonos son números al final)
                            val phonemeList = mutableListOf<String>()
                            val toneList = mutableListOf<Int>()
                            
                            for (item in phonemes) {
                                val itemStr = item.trim()
                                if (itemStr.isNotEmpty()) {
                                    // Intentar parsear como número (tono)
                                    val tone = itemStr.toIntOrNull()
                                    if (tone != null && tone in 0..5) {
                                        toneList.add(tone)
                                    } else {
                                        // Es un fonema
                                        phonemeList.add(itemStr)
                                    }
                                }
                            }
                            
                            // Si no hay tonos explícitos, usar tono por defecto (0 = sin tono)
                            val defaultTone = 0
                            
                            // Agregar silencio entre caracteres para mejor separación de palabras
                            if (!isFirstChar) {
                                val silenceTokenId = tokenToId["_"] ?: 0
                                tokenIds.add(silenceTokenId)
                                tones.add(0)
                            }
                            isFirstChar = false
                            
                            // Convertir cada fonema a token ID (todos los fonemas de un carácter juntos)
                            for (i in phonemeList.indices) {
                                val phonemeStr = phonemeList[i]
                                val tokenId = tokenToId[phonemeStr]
                                if (tokenId != null) {
                                    // Validar que el ID esté en un rango razonable
                                    if (tokenId >= 0 && tokenId < 200) {
                                        tokenIds.add(tokenId)
                                        // Usar el tono correspondiente o el por defecto
                                        val tone = if (i < toneList.size) toneList[i] else defaultTone
                                        tones.add(tone)
                                        Log.d(TAG, "Carácter '$charStr' -> fonema '$phonemeStr' -> token ID: $tokenId, tono: $tone")
                                    } else {
                                        Log.w(TAG, "Token ID $tokenId para fonema '$phonemeStr' fuera de rango válido")
                                    }
                                } else {
                                    Log.w(TAG, "Fonema '$phonemeStr' del carácter '$charStr' no encontrado en tokens del modelo ONNX")
                                }
                            }
                        } else {
                            // Fallback: usar pinyin_dict si está disponible
                            try {
                                val pinyinArray = PinyinHelper.toHanyuPinyinStringArray(char, pinyinFormat)
                                if (pinyinArray != null && pinyinArray.isNotEmpty()) {
                                    val pinyin = pinyinArray[0]
                                    Log.d(TAG, "Carácter '$charStr' no en lexicon, usando pinyin: '$pinyin'")
                                    
                                    val pinyinDictMap = pinyinDict
                                    if (pinyinDictMap != null) {
                                        val pinyinPhonemes = pinyinDictMap[pinyin]
                                        if (pinyinPhonemes != null && pinyinPhonemes.isNotEmpty()) {
                                            for (phoneme in pinyinPhonemes) {
                                                val phonemeStr = phoneme.toString()
                                                val tokenId = tokenToId[phonemeStr]
                                                if (tokenId != null && tokenId >= 0 && tokenId < 200) {
                                                    tokenIds.add(tokenId)
                                                    Log.d(TAG, "Fonema (pinyin) '$phonemeStr' -> token ID: $tokenId")
                                                }
                                            }
                                        } else {
                                            Log.w(TAG, "Pinyin '$pinyin' no encontrado en pinyin_dict")
                                        }
                                    } else {
                                        Log.w(TAG, "Carácter '$charStr' no encontrado en lexicon y pinyin_dict no disponible")
                                    }
                                } else {
                                    Log.w(TAG, "No se pudo convertir '$charStr' a pinyin")
                                }
                            } catch (e: BadHanyuPinyinOutputFormatCombination) {
                                Log.w(TAG, "Error al convertir '$charStr' a pinyin: ${e.message}")
                            }
                        }
                    } else {
                        // Si no es un carácter chino, buscar directamente en tokens
                        val tokenId = tokenToId[charStr]
                        if (tokenId != null) {
                            tokenIds.add(tokenId)
                        } else {
                            // Si no está en tokens, ignorar
                            Log.d(TAG, "Carácter no chino '$charStr' no encontrado en tokens, ignorando")
                        }
                    }
                }
                
                // Agregar padding de silencio al final para ayudar al modelo a completar el último carácter
                // Esto es especialmente importante para caracteres finales como "ni" (你)
                val finalSilenceCount = 3  // 3 tokens de silencio al final (~30-60ms)
                repeat(finalSilenceCount) {
                    tokenIds.add(silenceTokenId)
                    tones.add(0)
                }
            } else {
                // Fallback: no hay tokens cargados
                Log.w(TAG, "No hay tokens cargados, no se puede procesar el texto")
                return null
            }
            
            if (tokenIds.isEmpty()) {
                Log.w(TAG, "No se generaron token IDs")
                return null
            }
            
            // Asegurar que tenemos el mismo número de tonos que de tokens
            while (tones.size < tokenIds.size) {
                tones.add(0) // Tono por defecto
            }
            
            // Validar que todos los IDs estén en un rango válido
            val maxValidId = 200 // Rango de seguridad amplio
            val validPairs = tokenIds.zip(tones).filter { it.first >= 0 && it.first < maxValidId }
            
            if (validPairs.isEmpty()) {
                Log.e(TAG, "No hay token IDs válidos después de la validación")
                return null
            }
            
            // Los silencios ya están agregados entre caracteres en textToTokenIds
            // Solo necesitamos convertir a arrays
            val finalTokenIds = validPairs.map { it.first }.toIntArray()
            val finalTones = validPairs.map { it.second }.toIntArray()
            
            Log.d(TAG, "Texto convertido a ${finalTokenIds.size} token IDs con ${finalTones.size} tonos (con pausas)")
            Log.d(TAG, "Token IDs: ${finalTokenIds.take(50).joinToString(", ")}${if (finalTokenIds.size > 50) "..." else ""}")
            Log.d(TAG, "Tones: ${finalTones.take(50).joinToString(", ")}${if (finalTones.size > 50) "..." else ""}")
            
            // Log detallado de la secuencia de tokens para debugging
            val tokenSequence = finalTokenIds.asIterable().mapNotNull { id: Int ->
                tokenToId.entries.find { it.value == id }?.key
            }
            Log.d(TAG, "Secuencia de tokens: ${tokenSequence.take(50).joinToString(" ")}${if (tokenSequence.size > 50) "..." else ""}")
            
            return Pair(finalTokenIds, finalTones)
        } catch (e: Exception) {
            Log.e(TAG, "Error al convertir texto a token IDs: ${e.message}", e)
            return null
        }
    }
    
    /**
     * Carga el modelo ONNX copiándolo a un archivo temporal
     * Esto es más eficiente en memoria para modelos grandes (evita OutOfMemoryError)
     */
    private fun loadModelToFile(modelPath: String): java.io.File? {
        return try {
            val cacheDir = context.cacheDir
            val modelFile = java.io.File(cacheDir, "onnx_tts_model.onnx")
            
            // Si el archivo ya existe y tiene el tamaño correcto, reutilizarlo
            val inputStream = context.assets.open(modelPath)
            val expectedSize = inputStream.available()
            inputStream.close()
            
            if (modelFile.exists() && modelFile.length() == expectedSize.toLong()) {
                Log.d(TAG, "Modelo ONNX ya existe en caché: ${modelFile.absolutePath} (${modelFile.length()} bytes)")
                return modelFile
            }
            
            // Copiar modelo desde assets a archivo temporal en chunks
            Log.d(TAG, "Copiando modelo ONNX a archivo temporal (${expectedSize} bytes)...")
            val assetStream = context.assets.open(modelPath)
            val fileStream = java.io.FileOutputStream(modelFile)
            
            val buffer = ByteArray(8192) // 8KB chunks
            var bytesRead: Int
            var totalBytes = 0L
            
            while (assetStream.read(buffer).also { bytesRead = it } != -1) {
                fileStream.write(buffer, 0, bytesRead)
                totalBytes += bytesRead
                
                // Log progreso cada 10MB
                if (totalBytes % (10 * 1024 * 1024) == 0L) {
                    Log.d(TAG, "Copiado ${totalBytes / (1024 * 1024)}MB de ${expectedSize / (1024 * 1024)}MB...")
                }
            }
            
            assetStream.close()
            fileStream.close()
            
            Log.d(TAG, "Modelo ONNX copiado exitosamente: ${modelFile.absolutePath} (${modelFile.length()} bytes)")
            modelFile
        } catch (e: Exception) {
            Log.e(TAG, "Error al cargar modelo ONNX a archivo: ${e.message}", e)
            null
        }
    }
    
    @Deprecated("Usar loadModelToFile en su lugar para modelos grandes")
    private fun loadModelFile(modelPath: String): ByteArray? {
        return try {
            val inputStream = context.assets.open(modelPath)
            val bytes = inputStream.readBytes()
            inputStream.close()
            Log.d(TAG, "Modelo ONNX cargado: ${bytes.size} bytes")
            bytes
        } catch (e: Exception) {
            Log.e(TAG, "Error al cargar modelo ONNX: ${e.message}")
            null
        }
    }
    
    /**
     * Carga el archivo tokens.txt para mapear caracteres/tokens a IDs
     * Formato esperado: "token id" o solo "token" (donde el índice es el ID)
     */
    private fun loadTokens() {
        try {
            val inputStream = context.assets.open(TOKENS_PATH)
            val lines = inputStream.bufferedReader().readLines()
            inputStream.close()
            
            tokenToId.clear()
            lines.forEachIndexed { index, line ->
                val trimmedLine = line.trim()
                if (trimmedLine.isNotEmpty()) {
                    // Intentar parsear formato "token id"
                    val parts = trimmedLine.split(Regex("\\s+"), limit = 2)
                    if (parts.size == 2) {
                        // Formato: "token id"
                        val token = parts[0]
                        val id = parts[1].toIntOrNull()
                        if (id != null) {
                            tokenToId[token] = id
                        } else {
                            // Si no se puede parsear el ID, usar el índice
                            tokenToId[token] = index
                        }
                    } else {
                        // Formato: solo "token" (el índice es el ID)
                        tokenToId[trimmedLine] = index
                    }
                }
            }
            
            Log.d(TAG, "Tokens cargados: ${tokenToId.size}")
            // Mostrar algunos tokens de ejemplo para debugging
            val sampleTokens = tokenToId.entries.take(10)
            Log.d(TAG, "Ejemplos de tokens: ${sampleTokens.joinToString { "${it.key}=${it.value}" }}")
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo cargar tokens.txt: ${e.message}")
            Log.w(TAG, "Se usará mapeo básico de caracteres")
        }
    }
    
    /**
     * Carga el mapeo de caracteres chinos a fonemas desde lexicon.txt
     * Formato: "carácter fonema1 fonema2 ..." (separado por espacios)
     */
    private fun loadLexicon() {
        try {
            val inputStream = context.assets.open(LEXICON_PATH)
            val lines = inputStream.bufferedReader().readLines()
            inputStream.close()
            
            charToPhonemes.clear()
            var loadedCount = 0
            lines.forEach { line ->
                val trimmedLine = line.trim()
                if (trimmedLine.isNotEmpty() && !trimmedLine.startsWith("#")) {
                    // Formato: "carácter fonema1 fonema2 ..."
                    val parts = trimmedLine.split(Regex("\\s+"))
                    if (parts.size >= 2) {
                        val char = parts[0]
                        val phonemes = parts.subList(1, parts.size)
                        if (char.isNotEmpty() && phonemes.isNotEmpty()) {
                            charToPhonemes[char] = phonemes
                            loadedCount++
                        }
                    }
                }
            }
            
            Log.d(TAG, "Lexicon cargado: $loadedCount caracteres")
            // Mostrar algunos ejemplos
            val sampleChars = charToPhonemes.entries.take(5)
            sampleChars.forEach { (char, phonemes) ->
                Log.d(TAG, "  Ejemplo: '$char' -> ${phonemes.joinToString(" ")}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo cargar lexicon.txt: ${e.message}")
            Log.w(TAG, "Se usará pinyin_dict como fallback")
        }
    }
    
    /**
     * Carga el mapeo de pinyin a fonemas desde baker_mapper.json (fallback)
     */
    private fun loadBakerMapper() {
        try {
            val jsonString = context.assets.open(BAKER_MAPPER).bufferedReader().use { it.readText() }
            val type = object : TypeToken<Map<String, Any>>() {}.type
            val jsonMap = Gson().fromJson<Map<String, Any>>(jsonString, type)
            
            // Extraer pinyin_dict (solo para fallback)
            val pinyinDictRaw = jsonMap["pinyin_dict"] as? Map<*, *>
            pinyinDict = pinyinDictRaw?.mapKeys { it.key.toString() }?.mapValues { 
                when (val value = it.value) {
                    is List<*> -> value.map { it.toString() }
                    else -> emptyList<String>()
                }
            } as? Map<String, List<String>>
            
            Log.d(TAG, "Baker mapper cargado (fallback): pinyin_dict=${pinyinDict?.size}")
        } catch (e: Exception) {
            Log.d(TAG, "No se pudo cargar baker_mapper.json (opcional): ${e.message}")
            pinyinDict = null
        }
    }
    
    fun playAudio(audioData: ByteArray, onComplete: (() -> Unit)?) {
        scope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Reproduciendo audio: ${audioData.size} bytes")
                
                // Guardar audio en archivo temporal WAV para usar con MediaPlayer
                // Esto garantiza que se reproduzca todo el audio sin cortes
                val tempFile = java.io.File(context.cacheDir, "tts_audio_${System.currentTimeMillis()}.wav")
                
                // Crear archivo WAV con header correcto
                val wavFile = java.io.FileOutputStream(tempFile)
                
                // Escribir header WAV correctamente
                // El tamaño total del archivo es: 4 (RIFF) + 4 (tamaño) + 4 (WAVE) + 8 (fmt ) + 16 (formato) + 8 (data) + 4 (tamaño datos) + datos
                // Total header = 44 bytes, datos = audioData.size
                val dataSize = audioData.size
                val fileSize = 36 + dataSize  // 36 bytes de header + datos
                
                val longSampleRate = SAMPLE_RATE.toLong()
                val channels = 1
                val byteRate = SAMPLE_RATE * channels * 2
                val blockAlign = channels * 2
                val bitsPerSample = 16
                
                wavFile.write("RIFF".toByteArray())
                wavFile.write(intToByteArray(fileSize))  // Tamaño total del archivo - 8
                wavFile.write("WAVE".toByteArray())
                wavFile.write("fmt ".toByteArray())
                wavFile.write(intToByteArray(16)) // Subchunk1Size
                wavFile.write(shortToByteArray(1)) // AudioFormat (PCM)
                wavFile.write(shortToByteArray(channels.toShort()))
                wavFile.write(intToByteArray(longSampleRate.toInt()))
                wavFile.write(intToByteArray(byteRate))
                wavFile.write(shortToByteArray(blockAlign.toShort()))
                wavFile.write(shortToByteArray(bitsPerSample.toShort()))
                wavFile.write("data".toByteArray())
                wavFile.write(intToByteArray(dataSize))  // Tamaño de los datos de audio
                wavFile.write(audioData)
                wavFile.flush()
                wavFile.close()
                
                Log.d(TAG, "Archivo WAV creado: header=44 bytes, datos=${dataSize} bytes, total esperado=${44 + dataSize} bytes")
                
                Log.d(TAG, "Audio guardado en archivo temporal: ${tempFile.absolutePath} (${tempFile.length()} bytes)")
                
                // Reproducir con MediaPlayer desde el archivo
                withContext(Dispatchers.Main) {
                    val mediaPlayer = android.media.MediaPlayer()
                    
                    try {
                        mediaPlayer.setDataSource(tempFile.absolutePath)
                        mediaPlayer.prepare()
                        
                        val duration = mediaPlayer.duration
                        val fileSize = tempFile.length()
                        val expectedDuration = (audioData.size / 2.0 / SAMPLE_RATE * 1000).toInt()
                        
                        Log.d(TAG, "Reproduciendo audio con MediaPlayer:")
                        Log.d(TAG, "  - Archivo: ${tempFile.absolutePath}")
                        Log.d(TAG, "  - Tamaño archivo: $fileSize bytes")
                        Log.d(TAG, "  - Tamaño audio PCM: ${audioData.size} bytes")
                        Log.d(TAG, "  - Duración detectada por MediaPlayer: ${duration}ms")
                        Log.d(TAG, "  - Duración esperada: ${expectedDuration}ms")
                        
                        if (duration <= 0) {
                            Log.w(TAG, "⚠️ MediaPlayer no pudo detectar duración, usando duración esperada")
                        }
                        
                        mediaPlayer.setOnCompletionListener {
                            Log.d(TAG, "MediaPlayer completó la reproducción")
                            mediaPlayer.release()
                            // Eliminar archivo temporal
                            tempFile.delete()
                            onComplete?.invoke()
                        }
                        
                        mediaPlayer.setOnErrorListener { _, what, extra ->
                            Log.e(TAG, "Error en MediaPlayer: what=$what, extra=$extra")
                            mediaPlayer.release()
                            tempFile.delete()
                            onComplete?.invoke()
                            true
                        }
                        
                        mediaPlayer.start()
                        Log.d(TAG, "MediaPlayer iniciado")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error al configurar MediaPlayer: ${e.message}", e)
                        mediaPlayer.release()
                        tempFile.delete()
                        onComplete?.invoke()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al reproducir audio: ${e.message}", e)
                onComplete?.invoke()
            }
        }
    }
    
    private fun intToByteArray(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 24) and 0xFF).toByte()
        )
    }
    
    private fun shortToByteArray(value: Short): ByteArray {
        return byteArrayOf(
            (value.toInt() and 0xFF).toByte(),
            ((value.toInt() shr 8) and 0xFF).toByte()
        )
    }
    
    fun shutdown() {
        try {
            ortSession?.close()
            ortEnv?.close()
            ortSession = null
            ortEnv = null
            isInitialized = false
            scope.cancel()
            Log.d(TAG, "ONNX Runtime TTS apagado")
        } catch (e: Exception) {
            Log.e(TAG, "Error al liberar recursos ONNX: ${e.message}", e)
        }
    }
}

