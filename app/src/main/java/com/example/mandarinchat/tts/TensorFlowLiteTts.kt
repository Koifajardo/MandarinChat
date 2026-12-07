package com.example.mandarinchat.tts

import android.content.Context
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import org.tensorflow.lite.Interpreter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlinx.coroutines.*
import kotlin.math.*
import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination

/**
 * Wrapper para TensorFlow Lite TTS
 * Requiere modelos TTS preentrenados en assets/
 * 
 * Modelos necesarios (descargar desde ChineseTtsTflite):
 * - fastspeech2_quan.tflite (o tacotron2_quan.tflite)
 * - mb_melgan.tflite (vocoder)
 * - baker_mapper.json (mapeo de caracteres a fonemas)
 */
class TensorFlowLiteTts(private val context: Context) {
    private var fastSpeechInterpreter: Interpreter? = null
    private var vocoderInterpreter: Interpreter? = null
    private var isInitialized = false
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    
    companion object {
        private const val TAG = "TensorFlowLiteTts"
        private const val SAMPLE_RATE = 22050
        private const val MODEL_FASTSPEECH = "fastspeech2_quan.tflite"
        private const val MODEL_TACOTRON = "tacotron2_quan.tflite"
        private const val MODEL_VOCODER = "mb_melgan.tflite"
        private const val BAKER_MAPPER = "baker_mapper.json"
        private const val MAX_TEXT_LENGTH = 200 // Longitud máxima del texto
    }
    
    private var useTacotron = false
    
    private var bakerMapper: Map<String, List<String>>? = null
    private var symbolToId: Map<String, Int>? = null
    
    /**
     * Inicializa los modelos TensorFlow Lite
     */
    fun initialize(onInit: (Boolean) -> Unit) {
        scope.launch {
            try {
                Log.d(TAG, "Inicializando TensorFlow Lite TTS...")
                
                // Cargar modelo FastSpeech2
                val fastSpeechModel = loadModelFile(MODEL_FASTSPEECH)
                if (fastSpeechModel == null) {
                    Log.e(TAG, "No se encontró el modelo FastSpeech2. Descarga los modelos desde:")
                    Log.e(TAG, "https://github.com/benjaminwan/ChineseTtsTflite/releases")
                    onInit(false)
                    return@launch
                }
                
                // Configurar opciones del Interpreter para permitir formas dinámicas
                val options = Interpreter.Options().apply {
                    setNumThreads(4) // Usar 4 threads para mejor rendimiento
                    // Habilitar formas dinámicas si está disponible
                    try {
                        // En TensorFlow Lite 2.x, las formas dinámicas pueden estar habilitadas por defecto
                        // pero verificamos si el modelo las soporta
                        Log.d(TAG, "Configurando Interpreter con opciones optimizadas")
                    } catch (e: Exception) {
                        Log.w(TAG, "No se pudieron configurar todas las opciones: ${e.message}")
                    }
                }
                
                fastSpeechInterpreter = Interpreter(fastSpeechModel, options)
                
                // Verificar la forma de entrada del modelo
                val inputShape = fastSpeechInterpreter?.getInputTensor(0)?.shape()
                Log.d(TAG, "Modelo FastSpeech2 cargado. Forma de entrada: ${inputShape?.contentToString()}")
                
                // Verificar la forma de entrada inicial
                // El modelo puede tener forma [1, 1] inicialmente, pero se redimensiona antes de usar
                if (inputShape != null && inputShape.size == 2 && inputShape[0] == 1 && inputShape[1] == 1) {
                    Log.d(TAG, "Modelo tiene forma inicial [1, 1] - se redimensionará dinámicamente")
                }
                
                // Cargar modelo vocoder
                val vocoderModel = loadModelFile(MODEL_VOCODER)
                if (vocoderModel == null) {
                    Log.e(TAG, "No se encontró el modelo vocoder. Descarga los modelos desde:")
                    Log.e(TAG, "https://github.com/benjaminwan/ChineseTtsTflite/releases")
                    onInit(false)
                    return@launch
                }
                
                val vocoderOptions = Interpreter.Options().apply {
                    setNumThreads(4)
                }
                vocoderInterpreter = Interpreter(vocoderModel, vocoderOptions)
                
                val vocoderInputShape = vocoderInterpreter?.getInputTensor(0)?.shape()
                Log.d(TAG, "Modelo vocoder cargado. Forma de entrada: ${vocoderInputShape?.contentToString()}")
                
                // Cargar baker_mapper.json
                loadBakerMapper()
                
                isInitialized = true
                Log.d(TAG, "TensorFlow Lite TTS inicializado correctamente")
                onInit(true)
            } catch (e: Exception) {
                Log.e(TAG, "Error al inicializar TensorFlow Lite TTS: ${e.message}", e)
                onInit(false)
            }
        }
    }
    
    /**
     * Carga el mapeo de caracteres a fonemas desde baker_mapper.json
     */
    private fun loadBakerMapper() {
        try {
            val jsonString = context.assets.open(BAKER_MAPPER).bufferedReader().use { it.readText() }
            val type = object : TypeToken<Map<String, Any>>() {}.type
            val jsonMap = Gson().fromJson<Map<String, Any>>(jsonString, type)
            
            // Extraer symbol_to_id
            val symbolToIdRaw = jsonMap["symbol_to_id"] as? Map<*, *>
            symbolToId = symbolToIdRaw?.mapKeys { it.key.toString() }?.mapValues { 
                when (val value = it.value) {
                    is Number -> value.toInt()
                    is String -> value.toIntOrNull() ?: 0
                    else -> 0
                }
            }
            
            // Extraer pinyin_dict
            val pinyinDictRaw = jsonMap["pinyin_dict"] as? Map<*, *>
            bakerMapper = pinyinDictRaw?.mapKeys { it.key.toString() }?.mapValues { 
                when (val value = it.value) {
                    is List<*> -> value.map { it.toString() }
                    else -> emptyList<String>()
                }
            } as? Map<String, List<String>>
            
            Log.d(TAG, "Baker mapper cargado: symbol_to_id=${symbolToId?.size}, pinyin_dict=${bakerMapper?.size}")
        } catch (e: Exception) {
            Log.e(TAG, "Error al cargar baker_mapper.json: ${e.message}", e)
            bakerMapper = null
            symbolToId = null
        }
    }
    
    /**
     * Convierte texto chino a secuencia de fonemas usando TinyPinyin y baker_mapper
     */
    private fun textToPhonemes(text: String): List<Int>? {
        // Limpiar el texto: remover markdown pero mantener caracteres chinos y puntuación
        val cleanText = text
            .replace(Regex("\\*\\*"), "") // Remover markdown bold
            .replace(Regex("\\*"), "") // Remover asteriscos sueltos
            .trim()
        
        if (cleanText.isEmpty()) {
            Log.w(TAG, "Texto vacío después de limpiar")
            return null
        }
        
        val pinyinDict = bakerMapper ?: run {
            Log.e(TAG, "pinyin_dict no está cargado")
            return null
        }
        
        val symbolToIdMap = symbolToId ?: run {
            Log.e(TAG, "symbol_to_id no está cargado")
            return null
        }
        
        val phonemeIds = mutableListOf<Int>()
        
        // Agregar silencio inicial
        phonemeIds.add(symbolToIdMap["sil"] ?: 1)
        
        // Convertir cada carácter a pinyin y luego a fonemas
        for (char in cleanText) {
            val charStr = char.toString()
            
            // Si es un carácter chino, convertir a pinyin
            if (char.code in 0x4E00..0x9FFF) {
                try {
                    // Configurar formato de pinyin (sin tono, minúsculas)
                    val format = HanyuPinyinOutputFormat().apply {
                        caseType = HanyuPinyinCaseType.LOWERCASE
                        toneType = HanyuPinyinToneType.WITHOUT_TONE
                        vCharType = HanyuPinyinVCharType.WITH_V
                    }
                    
                    // Convertir carácter a pinyin
                    val pinyinArray = PinyinHelper.toHanyuPinyinStringArray(char, format)
                    if (pinyinArray != null && pinyinArray.isNotEmpty()) {
                        val pinyin = pinyinArray[0] // Usar la primera pronunciación
                        
                        // Buscar en pinyin_dict
                        val phonemes = pinyinDict[pinyin] as? List<*>
                        if (phonemes != null && phonemes.isNotEmpty()) {
                            // Convertir cada fonema a ID
                            // Los fonemas en pinyin_dict son símbolos básicos como "n", "i", "h", "ao"
                            // Estos deben estar en symbol_to_id
                            for (phoneme in phonemes) {
                                val phonemeStr = phoneme.toString()
                                val id = symbolToIdMap[phonemeStr]
                                if (id != null) {
                                    phonemeIds.add(id)
                                } else {
                                    // Si no se encuentra el símbolo básico, intentar con tono 3 (tono neutro común)
                                    val phonemeWithTone = "${phonemeStr}3"
                                    val idWithTone = symbolToIdMap[phonemeWithTone]
                                    if (idWithTone != null) {
                                        Log.d(TAG, "Usando '$phonemeWithTone' para '$phonemeStr'")
                                        phonemeIds.add(idWithTone)
                                    } else {
                                        Log.w(TAG, "Fonema '$phonemeStr' ni '$phonemeWithTone' encontrado en symbol_to_id")
                                    }
                                }
                            }
                        } else {
                            Log.w(TAG, "Pinyin '$pinyin' no encontrado en pinyin_dict para carácter '$charStr'")
                        }
                    } else {
                        Log.w(TAG, "No se pudo convertir carácter '$charStr' a pinyin")
                    }
                } catch (e: BadHanyuPinyinOutputFormatCombination) {
                    Log.w(TAG, "Error de formato al convertir '$charStr' a pinyin: ${e.message}")
                } catch (e: Exception) {
                    Log.w(TAG, "Error al convertir carácter '$charStr' a pinyin: ${e.message}")
                }
            } else if (char.isWhitespace()) {
                // Agregar silencio para espacios
                phonemeIds.add(symbolToIdMap["sil"] ?: 1)
            }
            // Ignorar otros caracteres (puntuación, etc.)
        }
        
        // Agregar silencio final y EOS
        phonemeIds.add(symbolToIdMap["sil"] ?: 1)
        phonemeIds.add(symbolToIdMap["eos"] ?: 218)
        
        if (phonemeIds.isEmpty()) {
            Log.w(TAG, "No se generaron fonemas del texto")
            return null
        }
        
        Log.d(TAG, "Texto convertido a ${phonemeIds.size} fonemas")
        return phonemeIds
    }
    
    /**
     * Genera audio desde texto usando TensorFlow Lite
     */
    suspend fun synthesize(text: String): ByteArray? = withContext(Dispatchers.Default) {
        if (!isInitialized) {
            Log.e(TAG, "TensorFlow Lite TTS no está inicializado")
            return@withContext null
        }
        
        if (fastSpeechInterpreter == null || vocoderInterpreter == null) {
            Log.e(TAG, "Modelos TensorFlow Lite no están cargados")
            return@withContext null
        }
        
        try {
            Log.d(TAG, "Sintetizando texto: ${text.take(30)}...")
            
            // Paso 1: Convertir texto a fonemas
            val phonemes = textToPhonemes(text)
            if (phonemes == null || phonemes.isEmpty()) {
                Log.w(TAG, "TensorFlow Lite no puede procesar este texto")
                Log.w(TAG, "→ Cambiando automáticamente a TTS Online...")
                return@withContext null
            }
            
            Log.d(TAG, "Fonemas generados: ${phonemes.size} IDs")
            Log.d(TAG, "IDs de fonemas: ${phonemes.take(20).joinToString(",")}...")
            
            // Paso 2: Preparar entrada para FastSpeech2
            // Según el código original, FastSpeech2 necesita 5 entradas:
            // 1. inputIds (Array<IntArray>) - los fonemas [batch, sequence_length]
            // 2. speaker_id (IntArray) - ID del hablante [0]
            // 3. speed (FloatArray) - velocidad [1.0]
            // 4. pitch (FloatArray) - tono [1.0]
            // 5. energy (FloatArray) - energía [1.0]
            
            val sequenceLength = phonemes.size
            val batchSize = 1
            
            // Redimensionar el tensor de entrada a la longitud real de la secuencia
            try {
                fastSpeechInterpreter?.resizeInput(0, intArrayOf(batchSize, sequenceLength))
                fastSpeechInterpreter?.allocateTensors()
                Log.d(TAG, "✓ Tensor de entrada redimensionado a [1, $sequenceLength]")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Error al redimensionar tensor: ${e.message}", e)
                return@withContext null
            }
            
            // Preparar las 5 entradas del modelo
            val inputIds = phonemes.toIntArray()
            val inputIdsArray = Array(1) { inputIds }
            val speakerId = intArrayOf(0)
            val speed = floatArrayOf(1.0f)
            val pitch = floatArrayOf(1.0f)
            val energy = floatArrayOf(1.0f)
            
            // Preparar salida - usar FloatBuffer como en el código original
            val outputBuffer = FloatBuffer.allocate(350000) // Tamaño máximo según el código original
            
            val outputMap = mutableMapOf<Int, Any>()
            outputMap[0] = outputBuffer
            
            // Paso 3: Ejecutar FastSpeech2 con todas las entradas
            try {
                val inputs = arrayOf<Any>(
                    inputIdsArray,
                    speakerId,
                    speed,
                    pitch,
                    energy
                )
                
                fastSpeechInterpreter?.runForMultipleInputsOutputs(inputs, outputMap)
                
                // Obtener el tamaño real de la salida
                val outputTensor = fastSpeechInterpreter?.getOutputTensor(0)
                val outputShape = outputTensor?.shape()
                val melChannels = outputShape?.getOrNull(2) ?: 80
                val actualSize = outputBuffer.position()
                val timeSteps = actualSize / melChannels
                
                Log.d(TAG, "✓ Mel-spectrogram generado: $timeSteps x $melChannels (${actualSize} valores)")
                
                // Convertir FloatBuffer a FloatArray para el vocoder
                val melSpectrogram = FloatArray(actualSize)
                outputBuffer.rewind()
                outputBuffer.get(melSpectrogram)
                
                // Continuar con el vocoder
                return@withContext processWithVocoder(melSpectrogram, timeSteps, melChannels)
            } catch (e: Exception) {
                Log.e(TAG, "✗ Error al ejecutar FastSpeech2: ${e.message}", e)
                e.printStackTrace()
                Log.w(TAG, "→ Cambiando automáticamente a TTS Online...")
                return@withContext null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error al sintetizar texto: ${e.message}", e)
            e.printStackTrace()
            null
        }
    }
    
    /**
     * Procesa el mel-spectrogram con el vocoder para generar audio
     */
    private suspend fun processWithVocoder(melSpectrogram: FloatArray, timeSteps: Int, melChannels: Int): ByteArray? = withContext(Dispatchers.Default) {
        try {
            // Paso 4: Convertir mel-spectrogram a audio usando vocoder
            // El vocoder espera entrada de forma [batch, time_steps, mel_channels]
            val vocoderInputShape = vocoderInterpreter?.getInputTensor(0)?.shape()
            Log.d(TAG, "Vocoder input shape: ${vocoderInputShape?.contentToString()}")
            
            // Redimensionar entrada del vocoder si es necesario
            try {
                vocoderInterpreter?.resizeInput(0, intArrayOf(1, timeSteps, melChannels))
                vocoderInterpreter?.allocateTensors()
                Log.d(TAG, "✓ Vocoder tensor redimensionado a [1, $timeSteps, $melChannels]")
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo redimensionar vocoder (puede tener forma fija): ${e.message}")
            }
            
            // Obtener el output shape del vocoder DESPUÉS de redimensionar
            val vocoderOutputShape = vocoderInterpreter?.getOutputTensor(0)?.shape()
            Log.d(TAG, "Vocoder output shape reportado: ${vocoderOutputShape?.contentToString()}")
            
            // El output shape puede no ser confiable después de redimensionar
            // Usar un buffer grande como en el código original (350000)
            // y confiar en position() para obtener el tamaño real
            val audioBuffer = FloatBuffer.allocate(350000)
            Log.d(TAG, "Buffer de audio creado con capacidad: 350000 muestras")
            
            // Crear buffer de entrada para el vocoder desde el FloatArray
            val melBuffer = ByteBuffer.allocateDirect(melSpectrogram.size * 4).apply {
                order(ByteOrder.nativeOrder())
                asFloatBuffer().apply {
                    put(melSpectrogram)
                }
                rewind()
            }
            
            try {
                vocoderInterpreter?.run(melBuffer, audioBuffer)
                Log.d(TAG, "✓ Audio generado desde mel-spectrogram: ${audioBuffer.position()} muestras")
            } catch (e: Exception) {
                Log.e(TAG, "✗ Error al ejecutar vocoder: ${e.message}", e)
                e.printStackTrace()
                return@withContext null
            }
            
            // Paso 5: Convertir FloatArray a ByteArray PCM (16-bit)
            val audioSamples = FloatArray(audioBuffer.position())
            audioBuffer.rewind()
            audioBuffer.get(audioSamples)
            
            // Convertir floats a PCM 16-bit
            val audioBytes = ByteArray(audioSamples.size * 2)
            var byteIndex = 0
            for (sample in audioSamples) {
                // Clamp sample to [-1.0, 1.0] range
                val clampedSample = sample.coerceIn(-1.0f, 1.0f)
                // Convert to 16-bit PCM
                val intSample = (clampedSample * 32767.0f).toInt().coerceIn(-32768, 32767)
                audioBytes[byteIndex++] = (intSample and 0xFF).toByte()
                audioBytes[byteIndex++] = ((intSample shr 8) and 0xFF).toByte()
            }
            
            Log.d(TAG, "✓ Audio PCM generado: ${audioBytes.size} bytes (${audioSamples.size} muestras)")
            return@withContext audioBytes
        } catch (e: Exception) {
            Log.e(TAG, "Error al sintetizar texto: ${e.message}", e)
            e.printStackTrace()
            null
        }
    }
    
    /**
     * Carga un modelo TensorFlow Lite desde assets
     */
    private fun loadModelFile(modelPath: String): MappedByteBuffer? {
        return try {
            val assetFileDescriptor = context.assets.openFd(modelPath)
            val inputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
            val fileChannel = inputStream.channel
            val startOffset = assetFileDescriptor.startOffset
            val declaredLength = assetFileDescriptor.declaredLength
            fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
        } catch (e: Exception) {
            Log.e(TAG, "Error al cargar modelo $modelPath: ${e.message}")
            null
        }
    }
    
    /**
     * Reproduce audio PCM usando AudioTrack de forma asíncrona
     */
    fun playAudio(audioData: ByteArray, onComplete: (() -> Unit)?) {
        scope.launch(Dispatchers.IO) {
            try {
                val bufferSize = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                
                val audioTrack = AudioTrack(
                    android.media.AudioManager.STREAM_MUSIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize,
                    AudioTrack.MODE_STREAM
                )
                
                audioTrack.play()
                
                // Escribir audio en chunks para mejor rendimiento
                val chunkSize = bufferSize
                var offset = 0
                while (offset < audioData.size) {
                    val remaining = audioData.size - offset
                    val writeSize = minOf(chunkSize, remaining)
                    val written = audioTrack.write(audioData, offset, writeSize)
                    if (written < 0) {
                        Log.e(TAG, "Error al escribir audio: $written")
                        break
                    }
                    offset += written
                }
                
                // Esperar a que termine la reproducción
                while (audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    delay(100)
                }
                
                audioTrack.stop()
                audioTrack.release()
                
                withContext(Dispatchers.Main) {
                    onComplete?.invoke()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al reproducir audio: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onComplete?.invoke()
                }
            }
        }
    }
    
    /**
     * Verifica si TensorFlow Lite TTS está inicializado
     */
    fun isInitialized(): Boolean = isInitialized
    
    /**
     * Libera recursos
     */
    fun release() {
        fastSpeechInterpreter?.close()
        vocoderInterpreter?.close()
        fastSpeechInterpreter = null
        vocoderInterpreter = null
        isInitialized = false
        scope.cancel()
    }
}



