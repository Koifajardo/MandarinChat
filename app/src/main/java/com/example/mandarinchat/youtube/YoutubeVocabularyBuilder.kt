package com.example.mandarinchat.youtube

import android.content.Context
import android.util.Log
import com.example.mandarinchat.api.ApiClient
import com.example.mandarinchat.api.ApiConfig
import com.example.mandarinchat.api.ChatMessage
import com.example.mandarinchat.api.DeepSeekRequest
import com.example.mandarinchat.data.YoutubePracticeItem
import com.example.mandarinchat.utils.HskDataLoader
import com.example.mandarinchat.utils.PinyinUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.IOException

/**
 * Convierte frases de subtítulos en una lista de palabras ordenada de
 * mayor a menor dificultad.
 *
 * - Segmentación: HanLP (vía PinyinUtils).
 * - Dificultad: nivel HSK 1-6; las palabras fuera de HSK son nivel 7 (las más difíciles).
 * - Orden: dificultad desc, luego longitud desc, luego frecuencia en el video desc,
 *   y por último orden de aparición.
 */
object YoutubeVocabularyBuilder {

    const val UNKNOWN_DIFFICULTY = 7

    private val CJK_REGEX = Regex("[\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uF900-\\uFAFF]")

    private data class HskEntry(val level: Int, val pinyin: String, val meaning: String)

    private class Accumulator(
        val chinese: String,
        val pinyin: String,
        val sourceLine: String,
        val order: Int
    ) {
        var count = 0
    }

    fun buildItems(context: Context, cues: List<SubtitleCue>): List<YoutubePracticeItem> {
        val hsk = loadHskIndex(context)
        val accumulators = LinkedHashMap<String, Accumulator>()

        cues.forEach { cue ->
            PinyinUtils.chineseToPinyinGrouped(cue.chinese).forEach { (word, pinyin) ->
                if (!CJK_REGEX.containsMatchIn(word)) return@forEach
                accumulators.getOrPut(word) {
                    Accumulator(word, pinyin, cue.chinese.take(80), accumulators.size)
                }.count++
            }
        }

        val sorted = accumulators.values.sortedWith(
            compareByDescending<Accumulator> { hsk[it.chinese]?.level ?: UNKNOWN_DIFFICULTY }
                .thenByDescending { it.chinese.length }
                .thenByDescending { it.count }
                .thenBy { it.order }
        )

        return sorted.map { acc ->
            val entry = hsk[acc.chinese]
            YoutubePracticeItem(
                chinese = acc.chinese,
                pinyin = entry?.pinyin ?: acc.pinyin,
                meaning = entry?.meaning.orEmpty(),
                hskLevel = entry?.level,
                difficulty = entry?.level ?: UNKNOWN_DIFFICULTY,
                sourceLine = acc.sourceLine
            )
        }
    }

    private fun loadHskIndex(context: Context): Map<String, HskEntry> {
        val index = HashMap<String, HskEntry>()
        HskDataLoader.loadAllLevels(context).forEach { (level, data) ->
            data.words.forEach { word ->
                val entry = HskEntry(
                    level = level,
                    pinyin = word.pinyin,
                    meaning = word.translation.es.ifEmpty { word.translation.en }
                )
                val previous = index[word.simplified]
                if (previous == null || entry.level < previous.level) {
                    index[word.simplified] = entry
                }
            }
        }
        return index
    }
}

/**
 * Pide a DeepSeek el significado en español de las palabras que no lo tienen (fuera de HSK).
 */
object YoutubeWordTranslator {

    private const val BATCH_SIZE = 40

    private data class Translation(val chinese: String?, val meaning: String?)

    /** Devuelve un mapa palabra china -> significado. Los lotes que fallan se omiten. */
    suspend fun translate(
        items: List<YoutubePracticeItem>,
        onProgress: (done: Int, total: Int) -> Unit
    ): Map<String, String> {
        val missing = items.filter { it.meaning.isBlank() }.map { it.chinese }.distinct()
        val result = HashMap<String, String>()

        missing.chunked(BATCH_SIZE).forEachIndexed { batchIndex, batch ->
            onProgress(batchIndex * BATCH_SIZE, missing.size)
            try {
                requestBatch(batch).forEach { t ->
                    val chinese = t.chinese?.trim()
                    val meaning = t.meaning?.trim()
                    if (!chinese.isNullOrEmpty() && !meaning.isNullOrEmpty()) {
                        result[chinese] = meaning
                    }
                }
            } catch (e: Exception) {
                Log.e("YoutubeTranslator", "Lote ${batchIndex + 1} fallido: ${e.message}", e)
            }
        }
        onProgress(missing.size, missing.size)
        return result
    }

    private suspend fun requestBatch(words: List<String>): List<Translation> {
        val systemPrompt = """Eres un experto en enseñanza de chino mandarín.
Para cada palabra china de la lista, indica su significado en español, breve y natural.
Responde ÚNICAMENTE con un array JSON con este formato, sin texto adicional:
[{"chinese": "palabra exactamente como en la lista", "meaning": "significado en español"}]"""

        val userPrompt = Gson().toJson(words)

        val request = DeepSeekRequest(
            model = "deepseek-chat",
            messages = listOf(
                ChatMessage(role = "system", content = systemPrompt),
                ChatMessage(role = "user", content = userPrompt)
            ),
            temperature = 0.3
        )

        val response = ApiClient.deepSeekApiService.sendMessage("Bearer ${ApiConfig.DEEPSEEK_API_KEY}", request)
        val content = response.choices.firstOrNull()?.message?.content.orEmpty()

        val start = content.indexOf('[')
        val end = content.lastIndexOf(']')
        if (start == -1 || end <= start) throw IOException("La respuesta de la IA no contiene JSON")

        val type = object : TypeToken<List<Translation>>() {}.type
        return Gson().fromJson(content.substring(start, end + 1), type)
    }
}
