package com.example.mandarinchat.utils

import android.content.Context
import android.util.Log
import com.example.mandarinchat.data.HskLevelData
import com.google.gson.Gson
import java.io.IOException

/**
 * Utilidad para cargar listas de vocabulario HSK desde archivos JSON en assets
 */
object HskDataLoader {

    private val cache = mutableMapOf<Int, HskLevelData>()

    /**
     * Carga un nivel HSK desde assets/hsk/hsk{level}.json
     */
    fun loadLevel(context: Context, level: Int): HskLevelData? {
        cache[level]?.let { return it }

        return try {
            val fileName = "hsk/hsk$level.json"
            val jsonString = context.assets.open(fileName).bufferedReader().use { it.readText() }
            val levelData = Gson().fromJson(jsonString, HskLevelData::class.java)
            cache[level] = levelData
            Log.d("HskDataLoader", "Cargado HSK $level: ${levelData.count} palabras")
            levelData
        } catch (e: IOException) {
            Log.e("HskDataLoader", "Error al cargar HSK $level: ${e.message}", e)
            null
        }
    }

    /**
     * Carga todos los niveles HSK disponibles (1-6)
     */
    fun loadAllLevels(context: Context): Map<Int, HskLevelData> {
        val levels = mutableMapOf<Int, HskLevelData>()
        for (level in 1..6) {
            loadLevel(context, level)?.let { levels[level] = it }
        }
        return levels
    }

    /**
     * Obtiene el conteo de palabras de un nivel
     */
    fun getLevelWordCount(context: Context, level: Int): Int {
        return loadLevel(context, level)?.count ?: 0
    }

    /**
     * Convierte las palabras HSK a KanjiCard
     */
    fun hskWordsToCards(hskData: HskLevelData, lastSeenMap: Map<String, Long> = emptyMap()): List<com.example.mandarinchat.data.KanjiCard> {
        return hskData.words.map { word ->
            com.example.mandarinchat.data.KanjiCard(
                kanji = word.simplified,
                pinyin = word.pinyin,
                meaning = word.translation.es.ifEmpty { word.translation.en },
                hskLevel = hskData.level,
                category = "hsk",
                lastSeen = lastSeenMap[word.simplified] ?: 0L
            )
        }
    }
}
